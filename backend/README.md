# AFTERDARK Cloud Run Backend (BYOK Gemini Vault)

This service securely validates, encrypts, tests, and manages each user's personal Gemini Developer API key. Raw API keys are **never** stored in Firestore client-readable collections, device storage, or logs.

## Architecture
- **Auth**: Every request verifies the caller's Firebase ID token (`Authorization: Bearer <idToken>`) with revocation checking.
- **Validation**: Sends a live minimal request to the Gemini Developer API using the `x-goog-api-key` header (never in URL query strings).
- **Encryption**: Encrypts keys using **Google Cloud KMS** with Additional Authenticated Data bound to `afterdark:<firebaseUid>`, preventing cross-user ciphertext replay.
- **Storage**:
  - Ciphertext stored in `server_encrypted_credentials/{uid}` (strictly denied to all Android clients by `firestore.rules`).
  - Non-sensitive metadata (`connected`, `status`, `keyLast4`, `credentialRef`, `selectedModel`, `lastValidatedAt`) mirrored to `user_ai_settings/{uid}` for real-time Android observation.

## Prerequisites & Deployment
1. Enable Cloud APIs on project `gen-lang-client-0243845833`:
   ```bash
   gcloud services enable run.googleapis.com cloudkms.googleapis.com cloudbuild.googleapis.com --project=gen-lang-client-0243845833
   ```
2. Create a KMS keyring and symmetric encryption key:
   ```bash
   gcloud kms keyrings create afterdark-vault --location=global --project=gen-lang-client-0243845833
   gcloud kms keys create gemini-user-keys --location=global --keyring=afterdark-vault --purpose=encryption --project=gen-lang-client-0243845833
   ```
3. Grant the Cloud Run runtime service account KMS encrypt/decrypt + Firestore user access:
   - `roles/cloudkms.cryptoKeyEncrypterDecrypter`
   - `roles/datastore.user`
   - `roles/firebaseauth.viewer`
4. Deploy from `/backend`:
   ```bash
   gcloud run deploy afterdark-api \
     --source . \
     --region us-central1 \
     --allow-unauthenticated \
     --set-env-vars FIREBASE_PROJECT_ID=gen-lang-client-0243845833,FIRESTORE_DATABASE_ID=ai-studio-android-afterdar-1ba63087-e492-4ab1-853d-8676c01375b4,KMS_CRYPTO_KEY_NAME=projects/gen-lang-client-0243845833/locations/global/keyRings/afterdark-vault/cryptoKeys/gemini-user-keys
   ```
5. Copy the resulting `https://...run.app` service URL into **AI Studio Secrets** (or `.env`) as `AFTERDARK_BACKEND_URL`.
