"use strict";

const crypto = require("node:crypto");
const express = require("express");
const helmet = require("helmet");
const rateLimit = require("express-rate-limit");
const admin = require("firebase-admin");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { KeyManagementServiceClient } = require("@google-cloud/kms");

const FIREBASE_PROJECT_ID = process.env.FIREBASE_PROJECT_ID;
const FIRESTORE_DATABASE_ID = process.env.FIRESTORE_DATABASE_ID;
const KMS_CRYPTO_KEY_NAME = process.env.KMS_CRYPTO_KEY_NAME;
const PORT = parseInt(process.env.PORT || "8080", 10);

const SUPPORTED_MODELS = new Set([
  "gemini-2.5-flash",
  "gemini-2.5-pro",
  "gemini-2.5-flash-lite",
]);

if (!FIREBASE_PROJECT_ID || !FIRESTORE_DATABASE_ID || !KMS_CRYPTO_KEY_NAME) {
  console.error(
    "Missing required environment variables: FIREBASE_PROJECT_ID, FIRESTORE_DATABASE_ID, KMS_CRYPTO_KEY_NAME"
  );
  process.exit(1);
}

admin.initializeApp({ projectId: FIREBASE_PROJECT_ID });
const db = getFirestore(admin.app(), FIRESTORE_DATABASE_ID);
const kmsClient = new KeyManagementServiceClient();

const app = express();
app.set("trust proxy", 1);
app.use(helmet());
app.use(express.json({ limit: "16kb" }));

const generalLimiter = rateLimit({
  windowMs: 60 * 1000,
  max: 30,
  standardHeaders: true,
  legacyHeaders: false,
  message: { errorCode: "RATE_LIMITED", message: "Too many requests. Please slow down." },
});

const connectLimiter = rateLimit({
  windowMs: 15 * 60 * 1000,
  max: 10,
  standardHeaders: true,
  legacyHeaders: false,
  message: {
    errorCode: "RATE_LIMITED",
    message: "Too many key validation attempts. Please wait a few minutes and try again.",
  },
});

app.use(generalLimiter);

async function requireFirebaseAuth(req, res, next) {
  const authHeader = req.headers.authorization || "";
  if (!authHeader.startsWith("Bearer ")) {
    return res.status(401).json({
      errorCode: "UNAUTHORIZED",
      message: "Missing Firebase ID token.",
    });
  }
  const idToken = authHeader.slice("Bearer ".length).trim();
  if (!idToken) {
    return res.status(401).json({
      errorCode: "UNAUTHORIZED",
      message: "Empty Firebase ID token.",
    });
  }
  try {
    const decoded = await admin.auth().verifyIdToken(idToken, true);
    req.uid = decoded.uid;
    return next();
  } catch {
    return res.status(401).json({
      errorCode: "INVALID_TOKEN",
      message: "Authentication expired. Please sign in again.",
    });
  }
}

async function encryptSecret(plaintext, uid) {
  const aad = Buffer.from(`afterdark:${uid}`, "utf8");
  const [result] = await kmsClient.encrypt({
    name: KMS_CRYPTO_KEY_NAME,
    plaintext: Buffer.from(plaintext, "utf8"),
    additionalAuthenticatedData: aad,
  });
  return Buffer.from(result.ciphertext).toString("base64");
}

async function decryptSecret(ciphertextB64, uid) {
  const aad = Buffer.from(`afterdark:${uid}`, "utf8");
  const [result] = await kmsClient.decrypt({
    name: KMS_CRYPTO_KEY_NAME,
    ciphertext: Buffer.from(ciphertextB64, "base64"),
    additionalAuthenticatedData: aad,
  });
  return Buffer.from(result.plaintext).toString("utf8");
}

async function validateGeminiKeyWithApi(apiKey, model) {
  // Pass key in header (never in URL query string) so it cannot leak into HTTP logs.
  const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent`;
  const response = await fetch(endpoint, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "x-goog-api-key": apiKey,
    },
    body: JSON.stringify({
      contents: [{ parts: [{ text: "Reply with OK" }] }],
      generationConfig: { maxOutputTokens: 4, temperature: 0 },
    }),
  });

  if (response.ok) {
    return { valid: true };
  }

  if (response.status === 400 || response.status === 401 || response.status === 403) {
    return {
      valid: false,
      errorCode: "INVALID_KEY",
      message: "Gemini rejected this API key. Verify that the key is active and has Gemini API access.",
    };
  }
  if (response.status === 429) {
    return {
      valid: false,
      errorCode: "QUOTA_EXCEEDED",
      message: "This API key reached its Gemini rate limit or quota. Please try again later.",
    };
  }
  return {
    valid: false,
    errorCode: "UPSTREAM_ERROR",
    message: "Unable to validate with the Gemini API right now. Please try again shortly.",
  };
}

function vaultDocRef(uid) {
  // Strictly server-only collection; firestore.rules denies all client access.
  return db.collection("server_encrypted_credentials").document(uid);
}

function settingsDocRef(uid) {
  return db.collection("user_ai_settings").document(uid);
}

app.get("/healthz", (_req, res) => {
  res.json({ ok: true });
});

app.post("/v1/gemini/connect", connectLimiter, requireFirebaseAuth, async (req, res) => {
  const uid = req.uid;
  const rawKey = typeof req.body?.apiKey === "string" ? req.body.apiKey.trim() : "";
  const requestedModel =
    typeof req.body?.preferredModel === "string" ? req.body.preferredModel.trim() : "gemini-2.5-flash";
  const model = SUPPORTED_MODELS.has(requestedModel) ? requestedModel : "gemini-2.5-flash";

  if (rawKey.length < 20 || rawKey.length > 256 || /\s/.test(rawKey)) {
    return res.status(400).json({
      errorCode: "INVALID_FORMAT",
      message: "Invalid Gemini API key format.",
    });
  }

  try {
    const check = await validateGeminiKeyWithApi(rawKey, model);
    if (!check.valid) {
      return res.status(422).json({
        errorCode: check.errorCode,
        message: check.message,
      });
    }

    const ciphertext = await encryptSecret(rawKey, uid);
    const keyLast4 = rawKey.slice(-4);
    const credentialRef = `kms_${crypto.randomBytes(10).toString("hex")}`;
    const nowMs = Date.now();

    const batch = db.batch();
    batch.set(vaultDocRef(uid), {
      userId: uid,
      ciphertext,
      credentialRef,
      updatedAt: FieldValue.serverTimestamp(),
    });

    const settingsSnap = await settingsDocRef(uid).get();
    const baseSettings = {
      userId: uid,
      connected: true,
      status: "connected",
      keyLast4,
      credentialRef,
      selectedModel: model,
      lastValidatedAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    };
    if (!settingsSnap.exists) {
      batch.set(settingsDocRef(uid), {
        ...baseSettings,
        createdAt: FieldValue.serverTimestamp(),
      });
    } else {
      batch.update(settingsDocRef(uid), baseSettings);
    }
    await batch.commit();

    return res.json({
      status: "connected",
      connected: true,
      keyLast4,
      selectedModel: model,
      validatedAtEpochMs: nowMs,
      message: "Gemini API key validated and encrypted.",
    });
  } catch (err) {
    console.error("connect_failed", { uid, code: err?.code || "UNKNOWN" });
    return res.status(500).json({
      errorCode: "SERVER_ERROR",
      message: "Unable to save your encrypted Gemini connection right now.",
    });
  }
});

app.get("/v1/gemini/status", requireFirebaseAuth, async (req, res) => {
  const uid = req.uid;
  try {
    const snap = await settingsDocRef(uid).get();
    if (!snap.exists) {
      return res.json({
        status: "disconnected",
        connected: false,
        selectedModel: "gemini-2.5-flash",
      });
    }
    const data = snap.data() || {};
    return res.json({
      status: data.status || "disconnected",
      connected: Boolean(data.connected),
      keyLast4: data.keyLast4 || null,
      selectedModel: data.selectedModel || "gemini-2.5-flash",
      validatedAtEpochMs: data.lastValidatedAt?.toMillis?.() || null,
    });
  } catch (err) {
    console.error("status_failed", { uid, code: err?.code || "UNKNOWN" });
    return res.status(500).json({
      errorCode: "SERVER_ERROR",
      message: "Unable to read Gemini connection status.",
    });
  }
});

app.post("/v1/gemini/test", connectLimiter, requireFirebaseAuth, async (req, res) => {
  const uid = req.uid;
  const requestedModel =
    typeof req.body?.model === "string" ? req.body.model.trim() : "gemini-2.5-flash";
  const model = SUPPORTED_MODELS.has(requestedModel) ? requestedModel : "gemini-2.5-flash";

  try {
    const vaultSnap = await vaultDocRef(uid).get();
    if (!vaultSnap.exists || !vaultSnap.data()?.ciphertext) {
      return res.status(404).json({
        errorCode: "NOT_CONNECTED",
        message: "No Gemini API key is currently connected.",
      });
    }

    const apiKey = await decryptSecret(vaultSnap.data().ciphertext, uid);
    const check = await validateGeminiKeyWithApi(apiKey, model);

    if (!check.valid) {
      const revoked = check.errorCode === "INVALID_KEY";
      if (revoked) {
        await settingsDocRef(uid).set(
          {
            userId: uid,
            connected: false,
            status: "invalid_or_revoked",
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
      }
      return res.status(422).json({
        status: revoked ? "invalid_or_revoked" : "connected",
        connected: !revoked,
        errorCode: check.errorCode,
        message: check.message,
      });
    }

    await settingsDocRef(uid).set(
      {
        userId: uid,
        connected: true,
        status: "connected",
        selectedModel: model,
        lastValidatedAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    return res.json({
      status: "connected",
      connected: true,
      selectedModel: model,
      validatedAtEpochMs: Date.now(),
      message: "Gemini connection verified.",
    });
  } catch (err) {
    console.error("test_failed", { uid, code: err?.code || "UNKNOWN" });
    return res.status(500).json({
      errorCode: "SERVER_ERROR",
      message: "Unable to test your Gemini connection right now.",
    });
  }
});

app.delete("/v1/gemini/disconnect", requireFirebaseAuth, async (req, res) => {
  const uid = req.uid;
  try {
    const batch = db.batch();
    batch.delete(vaultDocRef(uid));
    batch.set(
      settingsDocRef(uid),
      {
        userId: uid,
        connected: false,
        status: "disconnected",
        keyLast4: FieldValue.delete(),
        credentialRef: FieldValue.delete(),
        lastValidatedAt: FieldValue.delete(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    await batch.commit();

    return res.json({
      status: "disconnected",
      connected: false,
      message: "Gemini API key removed from the encrypted vault.",
    });
  } catch (err) {
    console.error("disconnect_failed", { uid, code: err?.code || "UNKNOWN" });
    return res.status(500).json({
      errorCode: "SERVER_ERROR",
      message: "Unable to disconnect your Gemini key right now.",
    });
  }
});

app.listen(PORT, () => {
  console.log(`AFTERDARK BYOK backend listening on port ${PORT}`);
});
