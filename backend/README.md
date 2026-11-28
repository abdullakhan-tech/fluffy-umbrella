# Zaythar AI — Python Companion Backend

FastAPI companion service for the Zaythar AI Android app. Protected APIs verify Firebase Authentication ID tokens and Firebase App Check tokens. AI provider credentials remain server-side.

## Security boundary

- `/health`, `/`, `/api/v1/status`, `/api/v1/personas`, `/api/v1/models`, and the static Orb hint are public metadata/health endpoints.
- Chat, streaming, agent-task, security-scan, session, and memory endpoints require `Authorization: Bearer <Firebase ID token>`; protected routes also require `X-Firebase-AppCheck: <App Check token>` by default.
- Firebase Admin validates ID tokens with revocation checking. Owner UID comes only from verified token claims; request bodies and session IDs cannot choose an owner.
- Sessions and saved memories are isolated by verified Firebase UID. The same client-chosen session ID or memory identifier does not cross account boundaries.
- Request bodies are capped at 256 KiB by default, including chunked requests. Strict Pydantic models reject unknown fields and client-supplied system messages.
- Authenticated requests are rate limited per UID and observed client IP. This is process-local defense in depth, not a distributed quota for multiple workers/instances.
- Generic error responses and logs omit exception messages and tracebacks because upstream provider URLs may contain credentials.
- CORS defaults to no allowed browser origins. Configure exact origins only when a browser client is deployed.

## Prerequisites and installation

- Python 3.10+
- A Firebase project with Authentication and App Check configured
- Firebase Admin Application Default Credentials with permission to verify Firebase tokens

```bash
cd backend
python -m venv .venv
# macOS/Linux:
source .venv/bin/activate
# Windows PowerShell:
# .venv\Scripts\Activate.ps1
pip install -r requirements.txt
cp .env.example .env
```

Set `FIREBASE_PROJECT_ID` in `.env`. For hosted deployments, prefer workload identity / Application Default Credentials. For local development, use `gcloud auth application-default login`, or point `GOOGLE_APPLICATION_CREDENTIALS` to a service-account file stored outside this repository. Never commit credentials.

Register the Android app with Firebase App Check. Use a debug token only in a local debug build. Production builds must use the configured production attestation provider. Do not disable App Check on a public deployment.

## Run locally

```bash
uvicorn app.main:app --host 127.0.0.1 --port 8000 --reload
```

The Android client obtains Firebase ID and App Check tokens from the installed Firebase SDK and sends both on protected API calls. A signed-in Firebase user is required. Release builds accept only HTTPS backend URLs; HTTP is restricted to loopback addresses in debug builds.

## API

| Method | Endpoint | Access / purpose |
|---|---|---|
| GET | `/health`, `/api/v1/status` | Public health |
| GET | `/api/v1/personas`, `/api/v1/models` | Public capability metadata |
| POST | `/api/v1/chat` | Firebase Auth + App Check; relevant saved-memory recall |
| POST | `/api/v1/chat/stream` | Firebase Auth + App Check; SSE streaming and relevant memory recall |
| POST | `/api/v1/agent/task` | Firebase Auth + App Check; deterministic tool allow-list |
| POST | `/api/v1/security/scan` | Firebase Auth + App Check |
| GET | `/api/v1/sessions` | List caller's sessions |
| GET / DELETE | `/api/v1/sessions/{id}` | Read/delete caller's session |
| POST | `/api/v1/sessions/{id}/chat` | Session-aware chat |
| GET | `/api/v1/memories?q=...` | Search caller's saved memories |
| POST | `/api/v1/memories` | Save a memory for the verified user |
| DELETE | `/api/v1/memories/{memory_id}` | Delete only caller's memory |
| GET | `/api/v1/orb/animation-state` | Public static UI hint |

A memory create payload has the shape:

```json
{
  "content": "User prefers concise voice replies.",
  "tags": ["voice", "preferences"]
}
```

The API does not accept an owner UID. It derives the owner from the verified Firebase ID token. Each user can save up to 500 memories; the quota check and insert execute in one SQLite write transaction. The API returns HTTP 409 when that user's capacity is reached. Memory search is bounded to the most recent 500 records and returns at most 50 results.

## Durable memory

Saved memories use SQLite at `MEMORY_DB_PATH` (default `data/zaythar_memory.sqlite3`, relative to the `backend/` working directory). SQLite records are owner-scoped, queries are parameterized, and the application uses a bounded relevance lookup to add up to five relevant memories to chat context.

Retrieved memories are inserted as a separate, bounded **untrusted user-context** message before the current user prompt. They are never promoted to a system message and must not override the user's current request or server policy. The older global `/api/v1/memory/facts` API and automatic shared-fact extraction remain disabled.

SQLite is a single-instance persistence adapter. Before using multiple workers or instances, replace it with a shared transactional database and shared quota enforcement. Keep database files private, back them up securely, and never commit them. The repository ignores local SQLite database, WAL, and shared-memory files.

## Tests

```bash
cd backend
PYTHONPATH=. pytest -v
```

Tests use synthetic Firebase identities and temporary SQLite databases; they do not require live Firebase credentials. Firestore rules emulator tests live at the repository root and separately verify Android Firestore data ownership and CRUD.

## Production limitations

- Session history is in process memory and is lost on restart; it is not durable session history.
- SQLite memory persistence is durable for a single backend instance only.
- The rate limiter is per process. Use a shared atomic store such as Redis or database transactions before scaling to multiple workers/instances.
- Production App Check enforcement, workload identity, HTTPS ingress, and deployed Firestore rules must be independently verified. A passing CI run does not prove production configuration.
- The backend does not deploy itself. Firebase project changes require authorized Firebase project access and a separately approved deployment.

## Container

The Docker image listens on `0.0.0.0` inside the container. Publish it only behind a trusted HTTPS reverse proxy or private service network, and provide Application Default Credentials through workload identity rather than copying credentials into the image.
