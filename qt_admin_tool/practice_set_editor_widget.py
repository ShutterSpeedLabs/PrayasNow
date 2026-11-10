"""
Practice set editor: admin creates/edits question sets for students.
Select questions from the master catalogue (all questions in Firestore)
or create new questions inline.
"""

from __future__ import annotations

from typing import Optional, List

from PyQt6.QtCore import Qt, QThread, pyqtSignal
from PyQt6.QtWidgets import (
    QWidget, QVBoxLayout, QHBoxLayout, QLabel, QLineEdit, QPushButton,
    QTableWidget, QTableWidgetItem, QAbstractItemView, QHeaderView,
    QMessageBox, QSpinBox, QCheckBox, QTextEdit, QSplitter, QGroupBox,
    QDoubleSpinBox,
)
from PyQt6.QtGui import QFont

from firebase_api import FirebaseClient, FirebaseError
from models import Question, PracticeSet


class FetchQuestionsThread(QThread):
    finished = pyqtSignal(list)   # list[dict] raw questions
    error = pyqtSignal(str)

    def __init__(self, client: FirebaseClient) -> None:
        super().__init__()
        self.client = client

    def run(self) -> None:
        try:
            docs = self.client.list_documents("questions")
            self.finished.emit(docs)
        except FirebaseError as exc:
            self.error.emit(str(exc))
        except Exception as exc:
            self.error.emit(str(exc))


class PracticeSetEditor(QWidget):
    """Admin tool to create / edit practice question sets."""

    set_saved = pyqtSignal(dict)   # saved set dict

    def __init__(
        self,
        client: FirebaseClient,
        manager: "PracticeSetManager",
        uid: str,
        display_name: str,
        parent=None,
    ) -> None:
        super().__init__(parent)
        self.client = client
        self.manager = manager
        self.uid = uid
        self.display_name = display_name
        self.all_questions: List[dict] = []
        self.editing_set_id: Optional[str] = None
        self._thread: Optional[QThread] = None
        self._build_ui()
        self.refresh_questions()

    # ------------------------------------------------------------------ ui

    def _build_ui(self) -> None:
        layout = QVBoxLayout(self)

        self.title_label = QLabel("Create New Question Set")
        self.title_label.setFont(QFont("Segoe UI, Arial", 16, QFont.Weight.Bold))
        layout.addWidget(self.title_label)

        meta = QGroupBox("Set Details")
        m_layout = QVBoxLayout(meta)
        self.title_edit = QLineEdit()
        self.title_edit.setPlaceholderText("Practice set title (e.g., Class 10 Science - Light)")
        m_layout.addWidget(QLabel("Title:"))
        m_layout.addWidget(self.title_edit)
        self.desc_edit = QTextEdit()
        self.desc_edit.setMaximumHeight(60)
        self.desc_edit.setPlaceholderText("Optional description for students")
        m_layout.addWidget(QLabel("Description:"))
        m_layout.addWidget(self.desc_edit)
        self.time_spin = QSpinBox()
        self.time_spin.setRange(0, 480)
        self.time_spin.setValue(30)
        self.time_spin.setSuffix(" minutes (0 = untimed)")
        m_layout.addWidget(QLabel("Time Limit:"))
        m_layout.addWidget(self.time_spin)
        self.public_cb = QCheckBox("Make visible to all students")
        self.public_cb.setChecked(True)
        m_layout.addWidget(self.public_cb)
        layout.addWidget(meta)

        splitter = QSplitter(Qt.Orientation.Horizontal)

        avail_group = QGroupBox("Available Questions (Catalogue)")
        avail_layout = QVBoxLayout(avail_group)
        self.avail_search = QLineEdit()
        self.avail_search.setPlaceholderText("Search by id, text, topic…")
        self.avail_search.textChanged.connect(self._filter_avail)
        avail_layout.addWidget(self.avail_search)
        self.avail_table = QTableWidget(0, 4)
        self.avail_table.setHorizontalHeaderLabels(["Id", "Text", "testId", "sectionId"])
        self.avail_table.horizontalHeader().setSectionResizeMode(1, QHeaderView.ResizeMode.Stretch)
        self.avail_table.setSelectionBehavior(QAbstractItemView.SelectionBehavior.SelectRows)
        self.avail_table.setSelectionMode(QAbstractItemView.SelectionMode.MultiSelection)
        self.avail_table.setEditTriggers(QAbstractItemView.EditTrigger.NoEditTriggers)
        avail_layout.addWidget(self.avail_table)
        splitter.addWidget(avail_group)

        sel_group = QGroupBox("Selected Questions (in this set)")
        sel_layout = QVBoxLayout(sel_group)
        self.sel_table = QTableWidget(0, 3)
        self.sel_table.setHorizontalHeaderLabels(["Id", "Text", "testId"])
        self.sel_table.horizontalHeader().setSectionResizeMode(1, QHeaderView.ResizeMode.Stretch)
        self.sel_table.setSelectionBehavior(QAbstractItemView.SelectionBehavior.SelectRows)
        self.sel_table.setSelectionMode(QAbstractItemView.SelectionMode.MultiSelection)
        self.sel_table.setEditTriggers(QAbstractItemView.EditTrigger.NoEditTriggers)
        sel_layout.addWidget(self.sel_table)

        btns = QHBoxLayout()
        self.add_btn = QPushButton("Add Selected →")
        self.add_btn.clicked.connect(self._add_selected)
        self.remove_btn = QPushButton("← Remove Selected")
        self.remove_btn.clicked.connect(self._remove_selected)
        btns.addWidget(self.add_btn)
        btns.addWidget(self.remove_btn)
        sel_layout.addLayout(btns)
        splitter.addWidget(sel_group)

        splitter.setStretchFactor(0, 1)
        splitter.setStretchFactor(1, 1)
        layout.addWidget(splitter)

        action = QHBoxLayout()
        self.save_btn = QPushButton("Save Question Set")
        self.save_btn.setDefault(True)
        self.save_btn.clicked.connect(self._save_set)
        action.addWidget(self.save_btn)
        self.cancel_btn = QPushButton("Cancel")
        self.cancel_btn.clicked.connect(self._clear_form)
        action.addWidget(self.cancel_btn)
        action.addStretch()
        self.set_count_label = QLabel("0 questions selected")
        action.addWidget(self.set_count_label)
        layout.addLayout(action)

        self.status = QLabel("")
        layout.addWidget(self.status)

    # ------------------------------------------------------------------ persistence

    def refresh_questions(self) -> None:
        if self._thread and self._thread.isRunning():
            return
        self.status.setText("Fetching questions from Firestore…")
        self._thread = FetchQuestionsThread(self.client)
        self._thread.finished.connect(self._on_questions_fetched)
        self._thread.error.connect(self._on_error)
        self._thread.start()

    def _on_questions_fetched(self, docs: list[dict]) -> None:
        self.all_questions = docs
        self._filter_avail()
        self.status.setText(f"Loaded {len(self.all_questions)} questions from catalogue.")

    def _on_error(self, message: str) -> None:
        self.status.setText(message)
        from PyQt6.QtWidgets import QMessageBox
        QMessageBox.critical(self, "Fetch failed", message)

    def _filter_avail(self) -> None:
        text = self.avail_search.text().strip().lower()
        self.avail_table.setRowCount(0)
        for q in self.all_questions:
            haystack = " ".join([
                q.get("id", ""), q.get("text", ""), q.get("testId", ""),
                q.get("sectionId", ""), q.get("topic", ""),
            ]).lower()
            if text and text not in haystack:
                continue
            r = self.avail_table.rowCount()
            self.avail_table.insertRow(r)
            self.avail_table.setItem(r, 0, QTableWidgetItem(q.get("id", "")))
            self.avail_table.setItem(r, 1, QTableWidgetItem(q.get("text", "")[:60]))
            self.avail_table.setItem(r, 2, QTableWidgetItem(q.get("testId", "")))
            self.avail_table.setItem(r, 3, QTableWidgetItem(q.get("sectionId", "")))
            self.avail_table.item(r, 0).setData(Qt.ItemDataRole.UserRole, q)

    def _add_selected(self) -> None:
        rows = self.avail_table.selectionModel().selectedRows()
        if not rows:
            return
        existing_ids = {
            self.sel_table.item(r, 0).data(Qt.ItemDataRole.UserRole).get("id", "")
            for r in range(self.sel_table.rowCount())
        }
        for item in rows:
            q = item.data(Qt.ItemDataRole.UserRole)
            qid = q.get("id", "")
            if qid in existing_ids:
                continue
            r = self.sel_table.rowCount()
            self.sel_table.insertRow(r)
            self.sel_table.setItem(r, 0, QTableWidgetItem(qid))
            self.sel_table.setItem(r, 1, QTableWidgetItem(q.get("text", "")[:60]))
            self.sel_table.setItem(r, 2, QTableWidgetItem(q.get("testId", "")))
            self.sel_table.item(r, 0).setData(Qt.ItemDataRole.UserRole, q)
            existing_ids.add(qid)
        self.set_count_label.setText(f"{self.sel_table.rowCount()} questions selected")

    def _remove_selected(self) -> None:
        rows = sorted(
            [r.row() for r in self.sel_table.selectionModel().selectedRows()],
            reverse=True,
        )
        for r in rows:
            self.sel_table.removeRow(r)
        self.set_count_label.setText(f"{self.sel_table.rowCount()} questions selected")

    def _save_set(self) -> None:
        title = self.title_edit.text().strip()
        if not title:
            QMessageBox.warning(self, "Missing title", "Please enter a title for the question set.")
            return
        if self.sel_table.rowCount() == 0:
            QMessageBox.warning(self, "No questions", "Please add at least one question to the set.")
            return

        question_ids = []
        for r in range(self.sel_table.rowCount()):
            item = self.sel_table.item(r, 0)
            q = item.data(Qt.ItemDataRole.UserRole)
            question_ids.append(q.get("id", ""))

        try:
            if self.editing_set_id:
                self.manager.update_practice_set(
                    set_id=self.editing_set_id,
                    title=title,
                    description=self.desc_edit.toPlainText(),
                    question_ids=question_ids,
                    time_limit_minutes=self.time_spin.value(),
                    is_public=self.public_cb.isChecked(),
                )
                self.status.setText(f"Question set '{title}' updated.")
            else:
                result = self.manager.create_practice_set(
                    title=title,
                    description=self.desc_edit.toPlainText(),
                    question_ids=question_ids,
                    time_limit_minutes=self.time_spin.value(),
                    created_by=self.uid,
                    created_by_name=self.display_name,
                    is_public=self.public_cb.isChecked(),
                )
                self.status.setText(f"Question set '{title}' created.")
                self.set_saved.emit(result)
            self._clear_form()
        except FirebaseError as exc:
            QMessageBox.critical(self, "Save failed", str(exc))

    def _clear_form(self) -> None:
        self.title_edit.clear()
        self.desc_edit.clear()
        self.time_spin.setValue(30)
        self.public_cb.setChecked(True)
        self.sel_table.setRowCount(0)
        self.set_count_label.setText("0 questions selected")
        self.editing_set_id = None
        self.title_label.setText("Create New Question Set")
        self.save_btn.setText("Save Question Set")

    def load_set_for_editing(self, pset: dict) -> None:
        self.editing_set_id = pset.get("id", "")
        self.title_edit.setText(pset.get("title", ""))
        self.desc_edit.setPlainText(pset.get("description", ""))
        self.time_spin.setValue(pset.get("timeLimitMinutes", 0))
        self.public_cb.setChecked(pset.get("isPublic", True))

        q_ids = pset.get("questionIds", [])
        self.sel_table.setRowCount(0)
        for qid in q_ids:
            try:
                raw = self.client.get_document("questions", qid)
                if raw:
                    r = self.sel_table.rowCount()
                    self.sel_table.insertRow(r)
                    self.sel_table.setItem(r, 0, QTableWidgetItem(qid))
                    self.sel_table.setItem(r, 1, QTableWidgetItem(raw.get("text", "")[:60]))
                    self.sel_table.setItem(r, 2, QTableWidgetItem(raw.get("testId", "")))
                    self.sel_table.item(r, 0).setData(Qt.ItemDataRole.UserRole, raw)
            except FirebaseError:
                continue
        self.set_count_label.setText(f"{self.sel_table.rowCount()} questions selected")
        self.title_label.setText("Edit Question Set")
        self.save_btn.setText("Update Question Set")