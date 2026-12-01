"""API tests for document extraction."""

from fastapi.testclient import TestClient

from app.main import app

import pytest

from app import security
from app.services.rate_limit import rate_limiter

AUTH_HEADERS = {"Authorization": "Bearer test:study-user", "X-Firebase-AppCheck": "test-app-check"}


@pytest.fixture(autouse=True)
def _authenticated(monkeypatch):
    """These routes call paid AI providers / parse uploads, so they require sign-in."""
    monkeypatch.setattr(security, "verify_firebase_id_token", lambda token: {"uid": token.split(":", 1)[1]})
    monkeypatch.setattr(security, "verify_app_check_token", lambda token: {"app_id": "test"})
    rate_limiter.reset()
    yield
    rate_limiter.reset()



def test_document_extract_endpoint_returns_text_and_in_memory_storage():
    with TestClient(app, headers=AUTH_HEADERS) as client:
        response = client.post(
            "/api/v1/files/extract",
            files={"file": ("brief.txt", b"Zaythar document test", "text/plain")},
        )
    assert response.status_code == 200
    payload = response.json()
    assert payload["filename"] == "brief.txt"
    assert payload["text"] == "Zaythar document test"
    assert payload["storage"] == "in_memory_only"
    assert payload["security_findings"] == []


def test_document_extract_endpoint_rejects_unsupported_files():
    with TestClient(app, headers=AUTH_HEADERS) as client:
        response = client.post(
            "/api/v1/files/extract",
            files={"file": ("script.py", b"print('not supported')", "text/x-python")},
        )
    assert response.status_code == 400
    assert "Unsupported file type" in response.json()["detail"]
