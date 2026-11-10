"""
Firebase Auth + Firestore REST client for the PrayasNow Qt admin tool.

Uses end-user Firebase Authentication (email/password) via the Identity Toolkit
REST API, then calls the Firestore REST API with the returned ID token. This keeps
the desktop tool subject to the same Firestore security rules as the Android app
(admins/{uid} existence grants write access to exams/tests/questions).

No google-services / admin SDK is required on the desktop — only the web API key
and project id (already shipped in app/google-services.json).
"""

from __future__ import annotations

import json
import time
from dataclasses import dataclass, asdict
from typing import Any, Optional, List

import requests

DEFAULT_API_KEY = "AIzaSyBjak5vflElJ0JZvnYlrIT6xi8ZUeDfsME"
DEFAULT_PROJECT_ID = "prayasnow-app-c8a0b"

AUTH_BASE = "https://identitytoolkit.googleapis.com/v1/projects/{project_id}/accounts"
FIRESTORE_BASE = (
    "https://firestore.googleapis.com/v1/projects/{project_id}"
    "/databases/(default)/documents"
)


class FirebaseError(Exception):
    """Raised when Firebase Auth or Firestore returns an error."""


@dataclass
class AuthResult:
    id_token: str
    refresh_token: str
    local_id: str
    expires_in: int
    email: str
    registered: bool = False


class FirebaseClient:
    """Thin wrapper over Firebase Auth + Firestore REST."""

    def __init__(
        self,
        api_key: str = DEFAULT_API_KEY,
        project_id: str = DEFAULT_PROJECT_ID,
        timeout: int = 20,
    ) -> None:
        self.api_key = api_key
        self.project_id = project_id
        self.timeout = timeout
        self.id_token: Optional[str] = None
        self.local_id: Optional[str] = None
        self.email: Optional[str] = None

    # ------------------------------------------------------------------ auth

    def sign_in_with_password(self, email: str, password: str) -> AuthResult:
        url = f"{AUTH_BASE.format(project_id=self.project_id)}:signInWithPassword"
        params = {"key": self.api_key}
        payload = {"email": email, "password": password, "returnSecureToken": True}
        resp = requests.post(url, params=params, json=payload, timeout=self.timeout)
        self._raise_for_status(resp, "sign in")
        data = resp.json()
        self.id_token = data["idToken"]
        self.local_id = data["localId"]
        self.email = email
        return AuthResult(
            id_token=data["idToken"],
            refresh_token=data["refreshToken"],
            local_id=data["localId"],
            expires_in=int(data.get("expiresIn", 0)),
            email=data.get("email", email),
            registered=data.get("registered", False),
        )

    def sign_up(self, email: str, password: str) -> AuthResult:
        url = f"{AUTH_BASE.format(project_id=self.project_id)}:signUp"
        params = {"key": self.api_key}
        payload = {"email": email, "password": password, "returnSecureToken": True}
        resp = requests.post(url, params=params, json=payload, timeout=self.timeout)
        self._raise_for_status(resp, "sign up")
        data = resp.json()
        self.id_token = data["idToken"]
        self.local_id = data["localId"]
        self.email = email
        return AuthResult(
            id_token=data["idToken"],
            refresh_token=data["refreshToken"],
            local_id=data["localId"],
            expires_in=int(data.get("expiresIn", 0)),
            email=data.get("email", email),
            registered=True,
        )

    def _auth_headers(self) -> dict[str, str]:
        if not self.id_token:
            raise FirebaseError("Not signed in. Sign in with Firebase first.")
        return {"Authorization": f"Bearer {self.id_token}"}

    # ---------------------------------------------------------------- firestore

    def _path(self, collection: str, document_id: Optional[str] = None) -> str:
        base = FIRESTORE_BASE.format(project_id=self.project_id)
        if document_id:
            return f"{base}/{collection}/{document_id}"
        return f"{base}/{collection}"

    @staticmethod
    def _raise_for_status(resp: requests.Response, action: str) -> None:
        if resp.status_code >= 400:
            detail = ""
            try:
                err = resp.json()
                error = err.get("error", {})
                detail = error.get("message", "") or error.get("details", "")
                if isinstance(detail, list):
                    detail = "; ".join(
                        str(d.get("message", d)) for d in detail if isinstance(d, dict)
                    )
            except (ValueError, KeyError, TypeError):
                detail = resp.text[:300]
            raise FirebaseError(f"{action} failed (HTTP {resp.status_code}): {detail}")

    # -- field value encoding / decoding (Firestore REST wire format) ---------

    @staticmethod
    def to_firestore_value(value: Any) -> dict[str, Any]:
        """Encode a Python value into a Firestore REST 'fields' value object."""
        if value is None:
            return {"nullValue": None}
        if isinstance(value, bool):
            return {"booleanValue": value}
        if isinstance(value, int):
            return {"integerValue": str(value)}
        if isinstance(value, float):
            return {"doubleValue": value}
        if isinstance(value, str):
            return {"stringValue": value}
        if isinstance(value, list):
            return {
                "arrayValue": {
                    "values": [FirebaseClient.to_firestore_value(v) for v in value]
                }
            }
        if isinstance(value, dict):
            return {
                "mapValue": {
                    "fields": {k: FirebaseClient.to_firestore_value(v) for k, v in value.items()}
                }
            }
        return {"stringValue": str(value)}

    @staticmethod
    def from_firestore_value(value: dict[str, Any]) -> Any:
        """Decode a Firestore REST 'fields' value object into a Python value."""
        if "nullValue" in value:
            return None
        if "booleanValue" in value:
            return value["booleanValue"]
        if "integerValue" in value:
            try:
                return int(value["integerValue"])
            except (TypeError, ValueError):
                return value["integerValue"]
        if "doubleValue" in value:
            return value["doubleValue"]
        if "stringValue" in value:
            return value["stringValue"]
        if "arrayValue" in value:
            return [
                FirebaseClient.from_firestore_value(v)
                for v in value.get("arrayValue", {}).get("values", [])
            ]
        if "mapValue" in value:
            fields = value.get("mapValue", {}).get("fields", {})
            return {k: FirebaseClient.from_firestore_value(v) for k, v in fields.items()}
        if "timestampValue" in value:
            return value["timestampValue"]
        return None

    @staticmethod
    def to_firestore_fields(doc: dict[str, Any]) -> dict[str, Any]:
        return {k: FirebaseClient.to_firestore_value(v) for k, v in doc.items()}

    @staticmethod
    def from_firestore_fields(fields: dict[str, Any]) -> dict[str, Any]:
        return {k: FirebaseClient.from_firestore_value(v) for k, v in fields.items()}

    # -- CRUD ------------------------------------------------------------------

    def get_document(self, collection: str, document_id: str) -> Optional[dict[str, Any]]:
        url = self._path(collection, document_id)
        resp = requests.get(url, headers=self._auth_headers(), timeout=self.timeout)
        if resp.status_code == 404:
            return None
        self._raise_for_status(resp, f"get {collection}/{document_id}")
        data = resp.json()
        fields = data.get("fields", {})
        record = self.from_firestore_fields(fields)
        record["id"] = data.get("name", "").split("/")[-1]
        record["createTime"] = data.get("createTime")
        record["updateTime"] = data.get("updateTime")
        return record

    def list_documents(
        self, collection: str, page_size: int = 500
    ) -> list[dict[str, Any]]:
        url = self._path(collection)
        params = {"pageSize": page_size}
        out: list[dict[str, Any]] = []
        next_page_token: Optional[str] = None
        while True:
            if next_page_token:
                params["pageToken"] = next_page_token
            resp = requests.get(url, headers=self._auth_headers(), params=params, timeout=self.timeout)
            self._raise_for_status(resp, f"list {collection}")
            data = resp.json()
            for doc in data.get("documents", []):
                fields = doc.get("fields", {})
                record = self.from_firestore_fields(fields)
                record["id"] = doc.get("name", "").split("/")[-1]
                record["createTime"] = doc.get("createTime")
                record["updateTime"] = doc.get("updateTime")
                out.append(record)
            next_page_token = data.get("nextPageToken")
            if not next_page_token:
                break
        return out

    def set_document(
        self,
        collection: str,
        document_id: str,
        doc: dict[str, Any],
        merge: bool = False,
    ) -> dict[str, Any]:
        url = self._path(collection, document_id)
        params = {}
        if merge:
            params["updateMask.fieldPaths"] = list(doc.keys())
        body = {"fields": self.to_firestore_fields(doc)}
        resp = requests.patch(
            url, headers=self._auth_headers(), params=params, json=body, timeout=self.timeout
        )
        self._raise_for_status(resp, f"set {collection}/{document_id}")
        return resp.json()

    def create_document(
        self,
        collection: str,
        doc: dict[str, Any],
    ) -> dict[str, Any]:
        url = self._path(collection)
        body = {"fields": self.to_firestore_fields(doc)}
        resp = requests.post(
            url, headers=self._auth_headers(), json=body, timeout=self.timeout
        )
        self._raise_for_status(resp, f"create {collection}")
        return resp.json()

    def delete_document(self, collection: str, document_id: str) -> None:
        url = self._path(collection, document_id)
        resp = requests.delete(url, headers=self._auth_headers(), timeout=self.timeout)
        if resp.status_code == 404:
            return
        self._raise_for_status(resp, f"delete {collection}/{document_id}")

    # -- convenience ----------------------------------------------------------

    def is_signed_in(self) -> bool:
        return bool(self.id_token)

    # =========================================================================
    #  PRACTICE SET / QUESTION REPORT / USER PROGRESS / LEADERBOARD
    # =========================================================================

    # ----- Practice Sets ------------------------------------------------------

    def list_practice_sets(self) -> list[dict[str, Any]]:
        return self.list_documents("practiceSets")

    def get_practice_set(self, set_id: str) -> Optional[dict[str, Any]]:
        return self.get_document("practiceSets", set_id)

    def create_practice_set(self, doc: dict[str, Any]) -> dict[str, Any]:
        resp = requests.post(
            self._path("practiceSets"),
            headers=self._auth_headers(),
            json={"fields": self.to_firestore_fields(doc)},
            timeout=self.timeout,
        )
        self._raise_for_status(resp, "create practiceSet")
        return resp.json()

    def update_practice_set(self, set_id: str, doc: dict[str, Any]) -> dict[str, Any]:
        return self.set_document("practiceSets", set_id, doc, merge=True)

    def delete_practice_set(self, set_id: str) -> None:
        self.delete_document("practiceSets", set_id)

    # ----- User Progress ------------------------------------------------------

    def list_user_progress(self, uid: Optional[str] = None) -> list[dict[str, Any]]:
        docs = self.list_documents("userProgress")
        if uid:
            docs = [d for d in docs if d.get("uid") == uid]
        return docs

    def save_progress(self, progress: dict[str, Any], doc_id: Optional[str] = None) -> dict[str, Any]:
        if doc_id:
            return self.set_document("userProgress", doc_id, progress, merge=False)
        resp = requests.post(
            self._path("userProgress"),
            headers=self._auth_headers(),
            json={"fields": self.to_firestore_fields(progress)},
            timeout=self.timeout,
        )
        self._raise_for_status(resp, "create userProgress")
        return resp.json()

    def update_progress(self, doc_id: str, progress: dict[str, Any]) -> dict[str, Any]:
        return self.set_document("userProgress", doc_id, progress, merge=True)

    # ----- Question Reports ---------------------------------------------------

    def list_reports(self, status: Optional[str] = None) -> list[dict[str, Any]]:
        docs = self.list_documents("questionReports")
        if status:
            docs = [d for d in docs if d.get("status") == status]
        return docs

    def create_report(self, doc: dict[str, Any], doc_id: Optional[str] = None) -> dict[str, Any]:
        if doc_id:
            return self.set_document("questionReports", doc_id, doc, merge=False)
        resp = requests.post(
            self._path("questionReports"),
            headers=self._auth_headers(),
            json={"fields": self.to_firestore_fields(doc)},
            timeout=self.timeout,
        )
        self._raise_for_status(resp, "create questionReport")
        return resp.json()

    def update_report(self, report_id: str, doc: dict[str, Any]) -> dict[str, Any]:
        return self.set_document("questionReports", report_id, doc, merge=True)

    # ----- Leaderboard --------------------------------------------------------

    def list_leaderboard(self, practice_set_id: Optional[str] = None) -> list[dict[str, Any]]:
        docs = self.list_documents("leaderboard")
        if practice_set_id:
            docs = [d for d in docs if d.get("practiceSetId") == practice_set_id]
        docs.sort(
            key=lambda d: (d.get("totalScore", 0), d.get("accuracy", 0.0)),
            reverse=True,
        )
        return docs

    def upsert_leaderboard_entry(self, entry: dict[str, Any], doc_id: str) -> dict[str, Any]:
        return self.set_document("leaderboard", doc_id, entry, merge=True)
