"""
Business logic layer for the Practice Set system.

Handles:
- Creating / editing / deleting practice sets (admin)
- Fetching questions for a set
- Recording / syncing user progress (offline-first)
- Computing per-set and global leaderboards
- Filing question reports
"""

from __future__ import annotations

import time
import json
import os
from typing import Optional, List, Dict, Any
from pathlib import Path

from firebase_api import FirebaseClient, FirebaseError
from models import (
    Question, QuestionReference, PracticeSet, UserProgress,
    QuestionReport, LeaderboardEntry, Exam, Test,
)

OFFLINE_DIR = Path.home() / ".prayasnow_admin" / "offline"


class PracticeSetManager:
    """Coordinates practice set operations between Firebase and local storage."""

    def __init__(self, client: FirebaseClient) -> None:
        self.client = client
        OFFLINE_DIR.mkdir(parents=True, exist_ok=True)

    # ------------------------------------------------------------------ practice sets

    def create_practice_set(
        self,
        title: str,
        description: str,
        question_ids: List[str],
        time_limit_minutes: int,
        created_by: str,
        created_by_name: str,
        is_public: bool = True,
    ) -> dict:
        now_ms = int(time.time() * 1000)
        doc = {
            "title": title,
            "description": description,
            "createdBy": created_by,
            "createdByName": created_by_name,
            "createdAtMs": now_ms,
            "questionIds": question_ids,
            "timeLimitMinutes": time_limit_minutes,
            "isActive": True,
            "isPublic": is_public,
            "totalQuestions": len(question_ids),
        }
        try:
            resp = self.client.create_practice_set(doc)
            doc_id = resp.get("name", "").split("/")[-1] if resp else ""
            doc["id"] = doc_id
            return doc
        except FirebaseError as exc:
            raise FirebaseError(f"Failed to create practice set: {exc}")

    def update_practice_set(
        self,
        set_id: str,
        title: str,
        description: str,
        question_ids: List[str],
        time_limit_minutes: int,
        is_public: bool,
    ) -> dict:
        doc = {
            "title": title,
            "description": description,
            "questionIds": question_ids,
            "timeLimitMinutes": time_limit_minutes,
            "isPublic": is_public,
            "totalQuestions": len(question_ids),
        }
        return self.client.update_practice_set(set_id, doc)

    def delete_practice_set(self, set_id: str) -> None:
        self.client.delete_practice_set(set_id)

    def get_practice_set(self, set_id: str) -> Optional[dict]:
        return self.client.get_practice_set(set_id)

    def list_practice_sets(self) -> List[dict]:
        return self.client.list_practice_sets()

    # ------------------------------------------------------------------ questions for a set

    def get_questions_for_set(self, practice_set: dict) -> List[Question]:
        """Fetch full Question objects for all questionIds in a practice set."""
        questions: List[Question] = []
        for qid in practice_set.get("questionIds", []):
            try:
                raw = self.client.get_document("questions", qid)
                if raw:
                    questions.append(Question.from_dict(raw))
            except FirebaseError:
                continue  # skip questions that can't be fetched
        # Preserve the order from questionIds
        ordered = {q.id: q for q in questions}
        return [ordered[qid] for qid in practice_set.get("questionIds", []) if qid in ordered]

    # ------------------------------------------------------------------ progress (offline-first)

    def _offline_path(self, uid: str, set_id: str) -> Path:
        return OFFLINE_DIR / f"{uid}_{set_id}.json"

    def _load_offline_progress(self, uid: str, set_id: str) -> List[dict]:
        path = self._offline_path(uid, set_id)
        if not path.exists():
            return []
        try:
            with open(path, "r", encoding="utf-8") as f:
                return json.load(f)
        except (json.JSONDecodeError, OSError):
            return []

    def _save_offline_progress(self, uid: str, set_id: str, progress: List[dict]) -> None:
        path = self._offline_path(uid, set_id)
        with open(path, "w", encoding="utf-8") as f:
            json.dump(progress, f, ensure_ascii=False, indent=2)

    def save_progress_locally(
        self,
        uid: str,
        set_id: str,
        question_id: str,
        selected_index: int,
        is_correct: bool,
        time_spent_seconds: int,
    ) -> None:
        """Save progress to local offline storage (and mark for sync)."""
        progress = self._load_offline_progress(uid, set_id)
        now_ms = int(time.time() * 1000)
        # update existing or append
        found = False
        for entry in progress:
            if entry.get("questionId") == question_id:
                entry.update(
                    selectedIndex=selected_index,
                    isCorrect=is_correct,
                    timeSpentSeconds=entry.get("timeSpentSeconds", 0) + time_spent_seconds,
                    submittedAtMs=now_ms,
                    isSynced=False,
                )
                found = True
                break
        if not found:
            progress.append(
                UserProgress(
                    uid=uid,
                    practiceSetId=set_id,
                    questionId=question_id,
                    selectedIndex=selected_index,
                    isCorrect=is_correct,
                    timeSpentSeconds=time_spent_seconds,
                    submittedAtMs=now_ms,
                    isSynced=False,
                ).to_dict()
            )
        self._save_offline_progress(uid, set_id, progress)

    def get_local_progress(self, uid: str, set_id: str) -> List[UserProgress]:
        raw = self._load_offline_progress(uid, set_id)
        return [UserProgress.from_dict(d) for d in raw]

    def sync_progress_to_firestore(self, uid: str, set_id: str) -> int:
        """Upload pending local progress to Firestore. Returns count synced."""
        progress = self._load_offline_progress(uid, set_id)
        synced = 0
        for entry in progress:
            if entry.get("isSynced"):
                continue
            try:
                doc_id = f"{uid}_{set_id}_{entry.get('questionId')}"
                self.client.update_progress(doc_id, entry)
                entry["isSynced"] = True
                synced += 1
            except FirebaseError:
                continue  # keep offline, retry next time
        self._save_offline_progress(uid, set_id, progress)
        return synced

    def sync_all_pending(self, uid: str) -> int:
        """Sync all pending progress for a user across all sets."""
        total = 0
        for path in OFFLINE_DIR.glob(f"{uid}_*.json"):
            set_id = path.stem.replace(f"{uid}_", "", 1)
            total += self.sync_progress_to_firestore(uid, set_id)
        return total

    # ------------------------------------------------------------------ results / leaderboard

    def compute_set_results(
        self, uid: str, set_id: str, questions: List[Question]
    ) -> dict:
        """Compute a user's result for a practice set from local progress."""
        progress = self._load_offline_progress(uid, set_id)
        q_map = {q.id: q for q in questions}

        total = len(questions)
        correct = 0
        total_time = 0
        attempted = 0

        for p in progress:
            qid = p.get("questionId")
            if qid not in q_map:
                continue
            attempted += 1
            total_time += p.get("timeSpentSeconds", 0)
            if p.get("isCorrect"):
                correct += 1

        accuracy = (correct / total * 100) if total else 0.0
        score = correct  # simple score: 1 point per correct

        return {
            "uid": uid,
            "setId": set_id,
            "totalQuestions": total,
            "attempted": attempted,
            "correct": correct,
            "score": score,
            "accuracy": round(accuracy, 2),
            "totalTimeSeconds": total_time,
        }

    def upsert_leaderboard_entry(
        self,
        uid: str,
        display_name: str,
        set_id: str,
        score: int,
        total_questions: int,
        accuracy: float,
        total_time: int,
    ) -> None:
        """Upsert a leaderboard entry for a user + set."""
        doc_id = f"{uid}_{set_id}"
        entry = {
            "uid": uid,
            "displayName": display_name,
            "practiceSetId": set_id,
            "totalScore": score,
            "totalQuestions": total_questions,
            "accuracy": round(accuracy, 2),
            "totalTimeSeconds": total_time,
            "lastAttemptAtMs": int(time.time() * 1000),
        }
        self.client.upsert_leaderboard_entry(doc_id, entry)

    def get_leaderboard(self, set_id: Optional[str] = None) -> List[LeaderboardEntry]:
        raw = self.client.list_leaderboard(set_id)
        return [LeaderboardEntry.from_dict(d) for d in raw]

    # ------------------------------------------------------------------ question reports

    def submit_report(
        self,
        question_id: str,
        reported_by: str,
        reported_by_name: str,
        reason: str,
        comment: str,
    ) -> dict:
        now_ms = int(time.time() * 1000)
        doc = {
            "questionId": question_id,
            "reportedBy": reported_by,
            "reportedByName": reported_by_name,
            "reason": reason,
            "comment": comment,
            "status": "open",
            "createdAtMs": now_ms,
        }
        return self.client.create_report(doc)

    def list_reports(self, status: Optional[str] = None) -> List[QuestionReport]:
        raw = self.client.list_reports(status)
        return [QuestionReport.from_dict(d) for d in raw]

    def resolve_report(self, report_id: str, resolved_by: str, status: str) -> dict:
        return self.client.update_report(
            report_id,
            {"status": status, "resolvedBy": resolved_by, "resolvedAtMs": int(time.time() * 1000)},
        )
