"""
Bulk JSON import.

Accepts either:
  1. A full content pack:  {"exams":[{id,name,tests:[{id,title,sections:[],questions:[...]}]}]}
  2. A flat questions list: {"questions":[{id,testId,examId,sectionId,...}]}
  3. A bare questions array: [{...}, {...}]

Validates every question (id required, >=2 options, correct index in range,
unique ids, http(s) imageUrl), reports all errors before writing anything, then
uploads exams, tests and questions to Firestore (questions first so tests can
reference them, then tests, then exams).
"""

from __future__ import annotations

import json
import time
from typing import Optional

from PyQt6.QtCore import Qt, QThread, pyqtSignal
from PyQt6.QtWidgets import (
    QWidget, QVBoxLayout, QHBoxLayout, QLabel, QPushButton, QTextEdit,
    QFileDialog, QMessageBox, QGroupBox, QFormLayout, QTableWidget,
    QTableWidgetItem, QHeaderView, QAbstractItemView, QCheckBox, QSpinBox,
)
from PyQt6.QtGui import QFont

from firebase_api import FirebaseClient, FirebaseError
from models import Question, QuestionReference, Exam, Test, TestSection


class ImportThread(QThread):
    progress = pyqtSignal(str)
    finished = pyqtSignal(int, int)   # questions_uploaded, errors_count
    error = pyqtSignal(str)

    def __init__(self, client: FirebaseClient, questions: list[dict],
                 exams: list[dict], tests: list[dict]) -> None:
        super().__init__()
        self.client = client
        self.questions = questions
        self.exams = exams
        self.tests = tests

    def run(self) -> None:
        try:
            uploaded = 0
            # 1) Questions
            total = len(self.questions)
            self.progress.emit("Uploading %d questions…" % total)
            for i, qdoc in enumerate(self.questions):
                qid = qdoc.get("id")
                qdoc["updatedAtMs"] = int(time.time() * 1000)
                self.client.set_document("questions", qid, qdoc, merge=False)
                uploaded += 1
                if (i + 1) % 20 == 0 or (i + 1) == total:
                    self.progress.emit("Questions %d/%d" % (i + 1, total))

            # 2) Tests
            for i, tdoc in enumerate(self.tests):
                tid = tdoc.get("id")
                tdoc["updatedAtMs"] = int(time.time() * 1000)
                self.client.set_document("tests", tid, tdoc, merge=False)
                self.progress.emit("Tests %d/%d" % (i + 1, len(self.tests)))

            # 3) Exams
            for i, edoc in enumerate(self.exams):
                eid = edoc.get("id")
                edoc["updatedAtMs"] = int(time.time() * 1000)
                self.client.set_document("exams", eid, edoc, merge=False)
                self.progress.emit("Exams %d/%d" % (i + 1, len(self.exams)))

            self.finished.emit(uploaded, 0)
        except FirebaseError as exc:
            self.error.emit(str(exc))
        except Exception as exc:
            self.error.emit("Import error: %s" % exc)


class JsonImport(QWidget):
    imported = pyqtSignal(int)

    def __init__(self, client: FirebaseClient, parent=None) -> None:
        super().__init__(parent)
        self.client = client
        self.questions: list[dict] = []
        self.exams: list[dict] = []
        self.tests: list[dict] = []
        self._thread: Optional[ImportThread] = None
        self._build_ui()

    def _build_ui(self) -> None:
        layout = QVBoxLayout(self)

        info = QLabel(
            "Paste a JSON content pack, or load a .json file. Supported shapes:\n"
            '  • {"exams":[{...,"tests":[...,"questions":[...]]}]}\n'
            '  • {"questions":[{...}]}\n'
            '  • [{...question objects...}]\n'
            "All question ids must be unique. Nothing is written until validation passes."
        )
        info.setWordWrap(True)
        info.setStyleSheet("color: #666;")
        layout.addWidget(info)

        btns = QHBoxLayout()
        self.load_btn = QPushButton("Load JSON file…")
        self.clear_btn = QPushButton("Clear")
        btns.addWidget(self.load_btn)
        btns.addWidget(self.clear_btn)
        btns.addStretch()
        layout.addLayout(btns)

        self.editor = QTextEdit()
        self.editor.setPlaceholderText("Paste JSON here…")
        layout.addWidget(self.editor)

        self.validate_btn = QPushButton("Validate")
        self.upload_btn = QPushButton("Upload to Firestore")
        self.upload_btn.setEnabled(False)
        act = QHBoxLayout()
        act.addWidget(self.validate_btn)
        act.addWidget(self.upload_btn)
        act.addStretch()
        layout.addLayout(act)

        # Validation results table
        self.results = QTableWidget(0, 3)
        self.results.setHorizontalHeaderLabels(["Level", "Id", "Message"])
        self.results.horizontalHeader().setSectionResizeMode(2, QHeaderView.ResizeMode.Stretch)
        self.results.setEditTriggers(QAbstractItemView.EditTrigger.NoEditTriggers)
        layout.addWidget(QLabel("Validation results:"))
        layout.addWidget(self.results)

        self.progress = QLabel("")
        layout.addWidget(self.progress)

        self.load_btn.clicked.connect(self._load_file)
        self.clear_btn.clicked.connect(self._clear)
        self.validate_btn.clicked.connect(self._validate)
        self.upload_btn.clicked.connect(self._upload)

    def _load_file(self) -> None:
        path, _ = QFileDialog.getOpenFileName(
            self, "Open JSON content pack", "", "JSON files (*.json);;All files (*)"
        )
        if not path:
            return
        try:
            with open(path, "r", encoding="utf-8") as f:
                text = f.read()
            self.editor.setPlainText(text)
            self._validate()
        except Exception as exc:
            QMessageBox.critical(self, "Read error", "Could not read file: %s" % exc)

    def _clear(self) -> None:
        self.editor.clear()
        self.results.setRowCount(0)
        self.progress.setText("")
        self.upload_btn.setEnabled(False)
        self.questions = []
        self.exams = []
        self.tests = []

    def _parse_pack(self, text: str) -> tuple[list[dict], list[dict], list[dict], list[str]]:
        """Return (questions, exams, tests, errors)."""
        errors: list[str] = []
        try:
            data = json.loads(text)
        except json.JSONDecodeError as exc:
            return [], [], [], ["Invalid JSON: %s" % exc]

        questions: list[dict] = []
        exams: list[dict] = []
        tests: list[dict] = []

        if isinstance(data, list):
            # Bare list of questions
            for item in data:
                if isinstance(item, dict):
                    questions.append(item)
        elif isinstance(data, dict):
            if "questions" in data and isinstance(data["questions"], list):
                questions.extend(data["questions"])
            if "exams" in data and isinstance(data["exams"], list):
                for ex in data["exams"]:
                    if not isinstance(ex, dict):
                        continue
                    exams.append(ex)
                    for t in ex.get("tests", []) or []:
                        if not isinstance(t, dict):
                            continue
                        # Carry examId into each test for reference completeness
                        t = dict(t)
                        t.setdefault("examId", ex.get("id", ""))
                        tests.append(t)
                        for q in t.get("questions", []) or []:
                            if not isinstance(q, dict):
                                continue
                            q = dict(q)
                            q.setdefault("testId", t.get("id", ""))
                            q.setdefault("examId", ex.get("id", ""))
                            questions.append(q)
            elif "tests" in data and isinstance(data["tests"], list):
                for t in data["tests"]:
                    tests.append(t)
                    for q in t.get("questions", []) or []:
                        questions.append(q)
        return questions, exams, tests, errors

    def _validate(self) -> None:
        text = self.editor.toPlainText().strip()
        if not text:
            self.results.setRowCount(0)
            self.progress.setText("Paste JSON first.")
            self.upload_btn.setEnabled(False)
            return
        questions, exams, tests, parse_errors = self._parse_pack(text)
        self.questions = questions
        self.exams = exams
        self.tests = tests

        errors = list(parse_errors)
        seen_ids = set()
        for q in questions:
            qid = q.get("id", "")
            if not qid:
                errors.append("Question missing 'id'.")
                continue
            if qid in seen_ids:
                errors.append("Duplicate question id: %s" % qid)
            seen_ids.add(qid)

        # Field-level validation using the Question model
        for q in questions:
            qmodel = Question.from_dict(q)
            for err in qmodel.validate():
                errors.append("%s: %s" % (qmodel.id or "(no id)", err))

        # Show results
        self.results.setRowCount(0)
        if errors:
            for err in errors:
                level = "ERROR"
                parts = err.split(": ", 1)
                qid = parts[0] if len(parts) == 2 else ""
                msg = parts[1] if len(parts) == 2 else err
                r = self.results.rowCount()
                self.results.insertRow(r)
                self.results.setItem(r, 0, QTableWidgetItem(level))
                self.results.setItem(r, 1, QTableWidgetItem(qid))
                self.results.setItem(r, 2, QTableWidgetItem(msg))
            self.progress.setText(
                "%d question(s) parsed, %d validation error(s). Fix before uploading."
                % (len(questions), len(errors))
            )
            self.upload_btn.setEnabled(False)
        else:
            self.progress.setText(
                "Valid: %d question(s), %d test(s), %d exam(s). Ready to upload."
                % (len(questions), len(tests), len(exams))
            )
            self.upload_btn.setEnabled(True)

    def _upload(self) -> None:
        if self._thread and self._thread.isRunning():
            return
        if not self.questions:
            QMessageBox.warning(self, "Nothing to upload", "No valid questions to upload.")
            return
        confirm = QMessageBox.question(
            self, "Confirm upload",
            "Upload %d question(s), %d test(s) and %d exam(s) to Firestore?"
            % (len(self.questions), len(self.tests), len(self.exams)),
            QMessageBox.StandardButton.Yes | QMessageBox.StandardButton.No,
        )
        if confirm != QMessageBox.StandardButton.Yes:
            return
        self.upload_btn.setEnabled(False)
        self.validate_btn.setEnabled(False)
        self.progress.setText("Uploading…")
        self._thread = ImportThread(self.client, self.questions, self.exams, self.tests)
        self._thread.progress.connect(self.progress.setText)
        self._thread.finished.connect(self._on_finished)
        self._thread.error.connect(self._on_error)
        self._thread.start()

    def _on_finished(self, uploaded: int, errors: int) -> None:
        self.upload_btn.setEnabled(True)
        self.validate_btn.setEnabled(True)
        self.progress.setText("Upload complete: %d question(s) written to Firestore." % uploaded)
        self.imported.emit(uploaded)

    def _on_error(self, message: str) -> None:
        self.upload_btn.setEnabled(True)
        self.validate_btn.setEnabled(True)
        self.progress.setText(message)
        QMessageBox.critical(self, "Upload failed", message)
