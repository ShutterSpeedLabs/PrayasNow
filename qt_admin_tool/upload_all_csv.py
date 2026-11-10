#!/usr/bin/env python3
"""
Convert all CSV question files to a JSON content pack and upload to Firestore.

Usage:
    python upload_all_csv.py

Steps:
  1. Reads all CSV files from csv_exports/ (recursively)
  2. Converts each row into a Question dict
  3. Groups questions into Tests (by testId) and Exams (by examId)
  4. Signs into Firebase Auth (email/password)
  5. Uploads questions → tests → exams to Firestore

Requires admin credentials: set FIREBASE_EMAIL and FIREBASE_PASSWORD env vars,
or they will be prompted interactively.
"""

import csv
import json
import os
import sys
import time
from pathlib import Path

# Add qt_admin_tool to path so we can import FirebaseClient
sys.path.insert(0, str(Path(__file__).resolve().parent / "qt_admin_tool"))

from firebase_api import FirebaseClient, FirebaseError

BASE_DIR = Path("csv_exports")
API_KEY = "AIzaSyBjak5vflElJ0JZvnYlrIT6xi8ZUeDfsME"
PROJECT_ID = "prayasnow-app-c8a0b"


def csv_row_to_question(row: dict, class_num: str, subject: str, sub_subject: str | None,
                        chapter_name: str) -> dict:
    """Convert a CSV row dict into a Question document dict."""
    options = [
        row.get("option1", "").strip(),
        row.get("option2", "").strip(),
        row.get("option3", "").strip(),
        row.get("option4", "").strip(),
    ]
    # Drop trailing empty options but keep at least 2
    while len(options) > 2 and not options[-1]:
        options.pop()

    correct_index = int(row.get("correctIndex", 0) or 0)

    return {
        "id": row.get("id", "").strip(),
        "testId": row.get("testId", "").strip(),
        "examId": row.get("examId", "").strip(),
        "sectionId": row.get("sectionId", "").strip(),
        "sectionName": row.get("sectionName", "").strip(),
        "text": row.get("text", "").strip(),
        "options": options,
        "correctIndex": correct_index,
        "explanation": row.get("explanation", "").strip(),
        "points": int(row.get("points", 1) or 1),
        "topic": row.get("topic", "").strip(),
        "difficulty": row.get("difficulty", "MEDIUM").strip(),
        "orderIndex": int(row.get("orderIndex", 0) or 0),
        "isActive": True,
        "textHi": row.get("textHi", "").strip(),
        "optionsHi": [],
        "explanationHi": row.get("explanationHi", "").strip(),
        "imageUrl": row.get("imageUrl", "").strip(),
        "refChapter": row.get("refChapter", "").strip(),
        "refPage": row.get("refPage", "").strip(),
        "refQuestionId": row.get("refQuestionId", "").strip(),
    }


def load_all_csvs(base_dir: Path) -> list[dict]:
    """Load all CSV files and return a list of question dicts."""
    questions = []
    csv_files = sorted(base_dir.rglob("*.csv"))
    print(f"Found {len(csv_files)} CSV files")

    for csv_file in csv_files:
        rel = csv_file.relative_to(base_dir)
        parts = rel.parts  # e.g. ("class_6", "science", "ch_01_xxx.csv")
        class_name = parts[0]  # class_6
        class_num = class_name.replace("class_", "")

        # Subject: could be direct (science) or nested (social_science/history)
        subject = parts[1] if len(parts) > 1 else ""
        sub_subject = parts[2] if len(parts) > 3 else None  # e.g. history under social_science

        chapter_name = csv_file.stem  # ch_01_xxx

        with open(csv_file, "r", encoding="utf-8") as f:
            reader = csv.DictReader(f)
            for row in reader:
                q = csv_row_to_question(row, class_num, subject, sub_subject, chapter_name)
                if q["id"] and q["text"]:
                    questions.append(q)

    print(f"Loaded {len(questions)} questions from CSV files")
    return questions


def build_content_pack(questions: list[dict]) -> dict:
    """Group questions into exams → tests → questions content pack."""
    # Group by examId
    exams_map: dict[str, dict] = {}
    tests_map: dict[str, dict] = {}

    for q in questions:
        eid = q["examId"]
        tid = q["testId"]

        if eid not in exams_map:
            exams_map[eid] = {
                "id": eid,
                "name": eid.replace("cbse-", "CBSE ").title(),
                "subject": "",
                "class": "",
                "totalTests": 0,
                "totalQuestions": 0,
                "createdAtMs": int(time.time() * 1000),
                "updatedAtMs": int(time.time() * 1000),
            }

        if tid not in tests_map:
            tests_map[tid] = {
                "id": tid,
                "examId": eid,
                "title": tid.replace(class_part(tid), "").replace("-", " ").title() or "Test",
                "subject": "",
                "class": "",
                "totalQuestions": 0,
                "createdAtMs": int(time.time() * 1000),
                "updatedAtMs": int(time.time() * 1000),
                "questionIds": [],
            }

        tests_map[tid]["questionIds"].append(q["id"])
        tests_map[tid]["totalQuestions"] += 1
        exams_map[eid]["totalQuestions"] += 1

    # Count tests per exam
    for tid, t in tests_map.items():
        exams_map[t["examId"]]["totalTests"] += 1

    exams = list(exams_map.values())
    tests = list(tests_map.values())

    return {
        "exams": exams,
        "tests": tests,
        "questions": questions,
    }


def class_part(tid: str) -> str:
    """Extract class_6 from a testId like 'class_6-science'."""
    return tid.split("-")[0] if "-" in tid else tid


def main():
    # ---- credentials ----
    email = os.environ.get("FIREBASE_EMAIL")
    password = os.environ.get("FIREBASE_PASSWORD")
    if not email:
        email = input("Firebase admin email: ").strip()
    if not password:
        import getpass
        password = getpass.getpass("Firebase admin password: ")

    # ---- load CSVs ----
    if not BASE_DIR.exists():
        print(f"ERROR: {BASE_DIR} not found. Run generate_all.py first.")
        sys.exit(1)

    questions = load_all_csvs(BASE_DIR)
    if not questions:
        print("ERROR: No questions loaded.")
        sys.exit(1)

    # ---- validate ----
    from models import Question
    seen_ids = set()
    errors = []
    for q in questions:
        qid = q.get("id", "")
        if not qid:
            errors.append("Question missing id")
            continue
        if qid in seen_ids:
            errors.append(f"Duplicate question id: {qid}")
        seen_ids.add(qid)

    for q in questions:
        qmodel = Question.from_dict(q)
        for err in qmodel.validate():
            errors.append(f"{qmodel.id}: {err}")

    if errors:
        print(f"VALIDATION ERRORS ({len(errors)}):")
        for err in errors[:20]:
            print(f"  {err}")
        if len(errors) > 20:
            print(f"  ... and {len(errors) - 20} more")
        print("\nFix errors before uploading.")
        sys.exit(1)

    print(f"All {len(questions)} questions validated OK")

    # ---- build content pack ----
    pack = build_content_pack(questions)
    print(f"Content pack: {len(pack['questions'])} questions, "
          f"{len(pack['tests'])} tests, {len(pack['exams'])} exams")

    # ---- sign in ----
    client = FirebaseClient(api_key=API_KEY, project_id=PROJECT_ID)
    try:
        result = client.sign_in_with_password(email, password)
        print(f"Signed in as {result.email} (uid={result.local_id})")
    except FirebaseError as exc:
        print(f"Sign-in failed: {exc}")
        print("Tip: create the admin account first via the Qt Admin Tool sign-up, "
              "or ensure admers/{uid} exists in Firestore.")
        sys.exit(1)

    # ---- upload questions ----
    print(f"\nUploading {len(pack['questions'])} questions to Firestore...")
    uploaded_q = 0
    for i, q in enumerate(pack["questions"]):
        q["updatedAtMs"] = int(time.time() * 1000)
        client.set_document("questions", q["id"], q, merge=False)
        uploaded_q += 1
        if (i + 1) % 50 == 0 or (i + 1) == len(pack["questions"]):
            print(f"  Questions {i + 1}/{len(pack['questions'])}")
    print(f"  ✓ {uploaded_q} questions uploaded")

    # ---- upload tests ----
    print(f"\nUploading {len(pack['tests'])} tests to Firestore...")
    for i, t in enumerate(pack["tests"]):
        t["updatedAtMs"] = int(time.time() * 1000)
        client.set_document("tests", t["id"], t, merge=False)
        if (i + 1) % 20 == 0 or (i + 1) == len(pack["tests"]):
            print(f"  Tests {i + 1}/{len(pack['tests'])}")
    print(f"  ✓ {len(pack['tests'])} tests uploaded")

    # ---- upload exams ----
    print(f"\nUploading {len(pack['exams'])} exams to Firestore...")
    for i, e in enumerate(pack["exams"]):
        e["updatedAtMs"] = int(time.time() * 1000)
        client.set_document("exams", e["id"], e, merge=False)
        if (i + 1) % 10 == 0 or (i + 1) == len(pack["exams"]):
            print(f"  Exams {i + 1}/{len(pack['exams'])}")
    print(f"  ✓ {len(pack['exams'])} exams uploaded")

    # ---- verify ----
    print("\n--- Verification ---")
    db_questions = client.list_documents("questions", page_size=1000)
    print(f"Questions in Firestore: {len(db_questions)}")
    db_tests = client.list_documents("tests", page_size=500)
    print(f"Tests in Firestore: {len(db_tests)}")
    db_exams = client.list_documents("exams", page_size=100)
    print(f"Exams in Firestore: {len(db_exams)}")

    print("\n=== UPLOAD COMPLETE ===")
    print(f"Questions: {len(pack['questions'])} → Firestore")
    print(f"Tests: {len(pack['tests'])} → Firestore")
    print(f"Exams: {len(pack['exams'])} → Firestore")


if __name__ == "__main__":
    main()