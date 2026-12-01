# Zaythar Office security boundary

## Current operating mode

The Office server currently uses one shared `OFFICE_KEY`. That is a prototype operator secret, not per-user authentication. Agent memory and task state under the server's local `data/` directory are shared by every client that can access the same Office instance with that key.

Run this server only for one trusted operator on a private network. Do not expose it as a multi-user or public assistant, and never put `OFFICE_KEY` in a browser bundle, APK, or other client-side asset.

## Firebase memory sync is disabled

The previous Firestore adapter wrote every agent to a global `agents/{agentName}` document. That path is not scoped to a verified Firebase UID. The adapter now fails closed: `firebaseReady()` is false, reads return `null`, writes return `false`, and `POST /api/firebase/sync` returns HTTP 503. Supplying a project ID, API key, or shared token does not re-enable it.

Local agent memory remains available to the single trusted Office operator; it is not multi-tenant storage.

## Requirements before cloud or multi-user memory

1. Verify each Firebase ID token server-side (including revocation where supported).
2. Derive the owner UID only from verified token claims; never trust a client-supplied UID.
3. Enforce App Check where the deployment requires it.
4. Store all memory beneath a UID-scoped path such as `users/{uid}/agents/{agentName}`.
5. Enforce owner-only Firestore rules and add two-account cross-user read/write regression tests.
6. Replace the shared `OFFICE_KEY` model with authenticated per-user sessions before exposing the Office API to multiple users.

Until those conditions are met, keep Office private and treat its shared local memory as single-operator prototype data.
