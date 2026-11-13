#!/usr/bin/env python3
"""
Upload all CSV question files to Firestore with correct field names for the mobile app.
Idempotent: re-running overwrites existing documents with latest field values.
"""

import csv
import os
import sys
import time
import getpass
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path

import requests

API_KEY = "AIzaSyBjak5vflElJ0JZvnYlrIT6xi8ZUeDfsME"
PROJECT_ID = "prayasnow-app-c8a0b"

AUTH_VERIFY_PASSWORD = "https://www.googleapis.com/identitytoolkit/v3/relyingparty/verifyPassword"
FIRESTORE_BASE = f"https://firestore.googleapis.com/v1/projects/{PROJECT_ID}/databases/(default)/documents"

BASE_DIR = Path("csv_exports")
MAX_WORKERS = 8


def sign_in(email: str, password: str) -> dict:
    resp = requests.post(
        AUTH_VERIFY_PASSWORD,
        params={"key": API_KEY},
        json={"email": email, "password": password, "returnSecureToken": True},
        timeout=20,
    )
    if resp.status_code >= 400:
        raise RuntimeError(f"Sign-in failed (HTTP {resp.status_code}): {resp.text[:200]}")
    data = resp.json()
    return {"id_token": data["idToken"], "local_id": data["localId"], "email": data.get("email", email)}


def auth_headers(id_token: str) -> dict:
    return {"Authorization": f"Bearer {id_token}"}


def to_firestore_value(value):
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
        return {"arrayValue": {"values": [to_firestore_value(v) for v in value]}}
    if isinstance(value, dict):
        return {"mapValue": {"fields": {k: to_firestore_value(v) for k, v in value.items()}}}
    return {"stringValue": str(value)}


def set_document(id_token: str, collection: str, doc_id: str, doc: dict) -> tuple[str, bool]:
    url = f"{FIRESTORE_BASE}/{collection}/{doc_id}"
    body = {"fields": {k: to_firestore_value(v) for k, v in doc.items()}}
    resp = requests.patch(url, headers=auth_headers(id_token), json=body, timeout=30)
    if resp.status_code >= 400:
        return doc_id, False
    return doc_id, True


def list_document_ids(id_token: str, collection: str, page_size: int = 500) -> set:
    url = f"{FIRESTORE_BASE}/{collection}"
    params = {"pageSize": page_size}
    ids = set()
    next_page_token = None
    while True:
        if next_page_token:
            params["pageToken"] = next_page_token
        resp = requests.get(url, headers=auth_headers(id_token), params=params, timeout=30)
        if resp.status_code >= 400:
            break
        data = resp.json()
        for doc in data.get("documents", []):
            ids.add(doc.get("name", "").split("/")[-1])
        next_page_token = data.get("nextPageToken")
        if not next_page_token:
            break
    return ids


_SEEN_IDS: dict[str, int] = {}


def _unique_id(raw_id: str, sub_subject: str | None) -> str:
    base = raw_id
    if sub_subject:
        key = base
        _SEEN_IDS[key] = _SEEN_IDS.get(key, 0) + 1
        if _SEEN_IDS[key] > 1:
            base = f"{raw_id}-{sub_subject[:3]}"
    return base


def csv_row_to_question(row: dict, sub_subject: str | None = None) -> dict:
    options = [
        (row.get("option1") or "").strip(),
        (row.get("option2") or "").strip(),
        (row.get("option3") or "").strip(),
        (row.get("option4") or "").strip(),
    ]
    while len(options) > 2 and not options[-1]:
        options.pop()

    raw_id = (row.get("id") or "").strip()
    correct_index = int((row.get("correctIndex") or 0) or 0)

    return {
        "id": _unique_id(raw_id, sub_subject),
        "testId": (row.get("testId") or "").strip(),
        "examId": (row.get("examId") or "").strip(),
        "sectionId": (row.get("sectionId") or "").strip(),
        "sectionName": (row.get("sectionName") or "").strip(),
        "text": (row.get("text") or "").strip(),
        "options": options,
        "correctOptionIndex": correct_index,
        "explanation": (row.get("explanation") or "").strip(),
        "points": int((row.get("points") or 1) or 1),
        "topic": (row.get("topic") or "").strip(),
        "difficulty": (row.get("difficulty") or "MEDIUM").strip(),
        "orderIndex": int((row.get("orderIndex") or 0) or 0),
        "isActive": True,
        "textHi": (row.get("textHi") or "").strip(),
        "optionsHi": [],
        "explanationHi": (row.get("explanationHi") or "").strip(),
        "imageUrl": "",
        "latexFormula": (row.get("latexFormula") or "").strip(),
        "formulaDisplay": (row.get("formulaDisplay") or "").strip(),
        "refChapter": (row.get("refChapter") or "").strip(),
        "refPage": (row.get("refPage") or "").strip(),
        "refQuestionId": (row.get("refQuestionId") or "").strip(),
        "updatedAtMs": int(time.time() * 1000),
    }


def load_all_csvs(base_dir: Path) -> list[dict]:
    questions = []
    csv_files = sorted(base_dir.rglob("*.csv"))
    print(f"Found {len(csv_files)} CSV files")
    for csv_file in csv_files:
        rel = csv_file.relative_to(base_dir)
        parts = rel.parts
        sub_subject = parts[2] if len(parts) > 3 else None
        with open(csv_file, "r", encoding="utf-8") as f:
            reader = csv.DictReader(f)
            for row in reader:
                q = csv_row_to_question(row, sub_subject)
                if q["id"] and q["text"]:
                    questions.append(q)
    print(f"Loaded {len(questions)} questions")
    return questions


def build_tests_and_exams(questions: list[dict]) -> tuple[list[dict], list[dict]]:
    tests_map, exams_map = {}, {}
    for q in questions:
        tid, eid = q["testId"], q["examId"]
        if tid not in tests_map:
            tests_map[tid] = {
                "id": tid, "examId": eid,
                "title": tid.replace("-", " ").title(),
                "description": f"Practice test for {tid}",
                "type": "PRACTICE",
                "durationMinutes": 0,
                "negativeMarkingPercent": 0,
                "sections": [{"id": f"{tid}-s1", "name": "General", "subjectName": ""}],
                "questionCount": 0,
                "maxMarks": 0,
                "difficulty": "MEDIUM",
                "isPublished": True,
                "isActive": True,
                "sortOrder": 0,
                "questionIds": [],
                "updatedAtMs": int(time.time() * 1000),
            }
        tests_map[tid]["questionIds"].append(q["id"])
        tests_map[tid]["questionCount"] += 1
        tests_map[tid]["maxMarks"] += q.get("points", 1)

        if eid not in exams_map:
            exams_map[eid] = {
                "id": eid, "name": eid.replace("cbse-", "CBSE ").title(),
                "shortName": eid.upper(),
                "description": f"{eid.replace('cbse-', 'CBSE ').title()} practice tests",
                "category": "SCHOOL",
                "groupName": "School",
                "iconName": "quiz",
                "color": "#156C4B",
                "sortOrder": 0,
                "isActive": True,
                "totalTests": 0,
                "totalQuestions": 0,
                "updatedAtMs": int(time.time() * 1000),
            }
        exams_map[eid]["totalTests"] += 1
        exams_map[eid]["totalQuestions"] += 1

    tests = list(tests_map.values())
    exams = list(exams_map.values())
    for t in tests:
        t.pop("questionIds", None)
    return tests, exams


def main():
    email = os.environ.get("FIREBASE_EMAIL")
    password = os.environ.get("FIREBASE_PASSWORD")
    if not email:
        email = input("Firebase admin email: ").strip()
    if not password:
        password = getpass.getpass("Firebase admin password: ")

    print("Signing in...")
    auth = sign_in(email, password)
    print(f"Signed in: {auth['email']}, uid={auth['local_id']}")

    if not BASE_DIR.exists():
        print(f"ERROR: {BASE_DIR} not found.")
        sys.exit(1)

    questions = load_all_csvs(BASE_DIR)
    if not questions:
        print("No questions loaded.")
        sys.exit(1)

    print(f"\nRe-uploading {len(questions)} questions with correct field names...")
    done = failed = 0
    with ThreadPoolExecutor(max_workers=MAX_WORKERS) as ex:
        futures = {
            ex.submit(set_document, auth["id_token"], "questions", q["id"], q): q["id"]
            for q in questions
        }
        for fut in as_completed(futures):
            _, ok = fut.result()
            if ok:
                done += 1
            else:
                failed += 1
    print(f"  ✓ {done} uploaded, {failed} failed")

    tests, exams = build_tests_and_exams(questions)
    print(f"\nRe-uploading {len(tests)} tests with correct field names...")
    done = failed = 0
    with ThreadPoolExecutor(max_workers=MAX_WORKERS) as ex:
        futures = {
            ex.submit(set_document, auth["id_token"], "tests", t["id"], t): t["id"]
            for t in tests
        }
        for fut in as_completed(futures):
            _, ok = fut.result()
            if ok:
                done += 1
            else:
                failed += 1
    print(f"  ✓ {done} uploaded, {failed} failed")

    print(f"\nRe-uploading {len(exams)} exams with correct field names...")
    done = failed = 0
    with ThreadPoolExecutor(max_workers=MAX_WORKERS) as ex:
        futures = {
            ex.submit(set_document, auth["id_token"], "exams", e["id"], e): e["id"]
            for e in exams
        }
        for fut in as_completed(futures):
            _, ok = fut.result()
            if ok:
                done += 1
            else:
                failed += 1
    print(f"  ✓ {done} uploaded, {failed} failed")

    print("\n--- Verification ---")
    print(f"Questions: {len(list_document_ids(auth['id_token'], 'questions', 2000))}")
    print(f"Tests: {len(list_document_ids(auth['id_token'], 'tests', 1000))}")
    print(f"Exams: {len(list_document_ids(auth['id_token'], 'exams', 500))}")
    print("\n=== UPLOAD COMPLETE ===")


if __name__ == "__main__":
    main()