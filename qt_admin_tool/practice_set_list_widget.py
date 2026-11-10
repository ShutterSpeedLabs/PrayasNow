"""
Question bank browser: list practice sets available from Firestore,
launch the editor for a selected set.
"""

from __future__ import annotations

from typing import Optional

from PyQt6.QtCore import Qt, QThread, pyqtSignal
from PyQt6.QtWidgets import (
    QWidget, QVBoxLayout, QHBoxLayout, QLabel, QLineEdit, QPushButton,
    QTableWidget, QTableWidgetItem, QAbstractItemView, QHeaderView,
    QMessageBox, QCheckBox,
)
from PyQt6.QtGui import QFont

from firebase_api import FirebaseClient, FirebaseError
from models import PracticeSet


class FetchThread(QThread):
    finished = pyqtSignal(list)   # list[dict]
    error = pyqtSignal(str)

    def __init__(self, client: FirebaseClient) -> None:
        super().__init__()
        self.client = client

    def run(self) -> None:
        try:
            docs = self.client.list_documents("practiceSets")
            self.finished.emit(docs)
        except FirebaseError as exc:
            self.error.emit(str(exc))
        except Exception as exc:
            self.error.emit(f"Fetch error: {exc}")


class DeleteThread(QThread):
    finished = pyqtSignal(str)
    error = pyqtSignal(str)

    def __init__(self, client: FirebaseClient, doc_id: str) -> None:
        super().__init__()
        self.client = client
        self.doc_id = doc_id

    def run(self) -> None:
        try:
            self.client.delete_practice_set(self.doc_id)
            self.finished.emit(self.doc_id)
        except FirebaseError as exc:
            self.error.emit(str(exc))
        except Exception as exc:
            self.error.emit(f"Delete error: {exc}")


class PracticeSetList(QWidget):
    """List of practice sets fetched from Firestore."""

    edit_requested = pyqtSignal(object)   # PracticeSet dict
    refreshed = pyqtSignal(int)

    def __init__(self, client: FirebaseClient, parent=None) -> None:
        super().__init__(parent)
        self.client = client
        self.sets: List[dict] = []
        self._thread: Optional[QThread] = None
        self._build_ui()

    def _build_ui(self) -> None:
        from PyQt6.QtWidgets import QVBoxLayout, QHBoxLayout, QLabel, QLineEdit, QPushButton, QCheckBox

        layout = QVBoxLayout(self)

        bar = QHBoxLayout()
        self.refresh_btn = QPushButton("Refresh from Firestore")
        self.search_edit = QLineEdit()
        self.search_edit.setPlaceholderText("Search by title, description…")
        self.is_public_cb = QCheckBox("Public only")
        self.is_public_cb.setChecked(True)
        bar.addWidget(self.refresh_btn)
        bar.addStretch()
        bar.addWidget(QLabel("Filter:"))
        bar.addWidget(self.search_edit)
        bar.addWidget(self.is_public_cb)
        layout.addLayout(bar)

        self.table = QTableWidget(0, 6)
        self.table.setHorizontalHeaderLabels([
            "Id", "Title", "Questions", "Time (min)", "Active", "Public"
        ])
        self.table.horizontalHeader().setSectionResizeMode(1, QHeaderView.ResizeMode.Stretch)
        self.table.setSelectionBehavior(QAbstractItemView.SelectionBehavior.SelectRows)
        self.table.setSelectionMode(QAbstractItemView.SelectionMode.SingleSelection)
        self.table.setEditTriggers(QAbstractItemView.EditTrigger.NoEditTriggers)
        self.table.doubleClicked.connect(self._on_double_click)
        layout.addWidget(self.table)

        btns = QHBoxLayout()
        self.edit_btn = QPushButton("Edit selected")
        self.delete_btn = QPushButton("Delete selected")
        self.delete_btn.setStyleSheet("color: #b00020;")
        self.edit_btn.setEnabled(False)
        self.delete_btn.setEnabled(False)
        btns.addWidget(self.edit_btn)
        btns.addWidget(self.delete_btn)
        btns.addStretch()
        self.count_label = QLabel("0 sets")
        btns.addWidget(self.count_label)
        layout.addLayout(btns)

        self.status = QLabel("")
        layout.addWidget(self.status)

        self.refresh_btn.clicked.connect(self.refresh)
        self.search_edit.textChanged.connect(self._apply_filter)
        self.is_public_cb.toggled.connect(self._apply_filter)
        self.table.selectionModel().selectionChanged.connect(self._on_selection_changed)
        self.edit_btn.clicked.connect(self._on_edit)
        self.delete_btn.clicked.connect(self._on_delete)

    def refresh(self) -> None:
        if self._thread and self._thread.isRunning():
            return
        self.status.setText("Fetching question sets from Firestore…")
        self.refresh_btn.setEnabled(False)
        self._thread = FetchThread(self.client)
        self._thread.finished.connect(self._on_fetched)
        self._thread.error.connect(self._on_error)
        self._thread.start()

    def _on_fetched(self, docs: list[dict]) -> None:
        self.refresh_btn.setEnabled(False)
        self.refresh_btn.setEnabled(True)
        self.sets = docs
        self.status.setText(f"Loaded {len(self.sets)} question set(s) from Firestore.")
        self._apply_filter()
        self.refreshed.emit(len(self.sets))

    def _on_error(self, message: str) -> None:
        self.refresh_btn.setEnabled(True)
        self.status.setText(message)
        from PyQt6.QtWidgets import QMessageBox
        QMessageBox.critical(self, "Fetch failed", message)

    def _apply_filter(self) -> None:
        text = self.search_edit.text().strip().lower()
        public_only = self.is_public_cb.isChecked()
        rows = []
        for s in self.sets:
            if public_only and not s.get("isPublic", True):
                continue
            if text:
                haystack = " ".join([
                    s.get("id", ""), s.get("title", ""), s.get("description", "")
                ]).lower()
                if text not in haystack:
                    continue
            rows.append(s)
        self._fill_table(rows)

    def _fill_table(self, sets: list[dict]) -> None:
        self.table.setRowCount(0)
        for s in sets:
            r = self.table.rowCount()
            self.table.insertRow(r)
            self.table.setItem(r, 0, QTableWidgetItem(s.get("id", "")))
            self.table.setItem(r, 1, QTableWidgetItem(s.get("title", "")))
            self.table.setItem(r, 2, QTableWidgetItem(str(s.get("totalQuestions", 0))))
            self.table.setItem(r, 3, QTableWidgetItem(str(s.get("timeLimitMinutes", 0))))
            self.table.setItem(r, 4, QTableWidgetItem("Yes" if s.get("isActive", True) else "No"))
            self.table.setItem(r, 5, QTableWidgetItem("Yes" if s.get("isPublic", True) else "No"))
            self.table.item(r, 0).setData(Qt.ItemDataRole.UserRole, s)
        self.count_label.setText(f"{len(sets)} set(s)")

    def _on_selection_changed(self) -> None:
        sel = self.table.selectedItems()
        enabled = bool(sel)
        self.edit_btn.setEnabled(enabled)
        self.delete_btn.setEnabled(enabled)

    def _selected_set(self) -> Optional[dict]:
        sel = self.table.selectedItems()
        if not sel:
            return None
        item = sel[0]
        return item.data(Qt.ItemDataRole.UserRole)

    def _on_double_click(self, index) -> None:
        s = self._selected_set()
        if s:
            self.edit_requested.emit(s)

    def _on_edit(self) -> None:
        s = self._selected_set()
        if s:
            self.edit_requested.emit(s)

    def _on_delete(self) -> None:
        s = self._selected_set()
        if not s:
            return
        confirm = QMessageBox.question(
            self, "Delete question set",
            f"Delete question set '{s.get('title', '')}' ({s.get('id', '')})? "
            "This cannot be undone.",
            QMessageBox.StandardButton.Yes | QMessageBox.StandardButton.No,
        )
        if confirm != QMessageBox.StandardButton.Yes:
            return
        if self._thread and self._thread.isRunning():
            return
        self.status.setText(f"Deleting {s.get('id', '')}…")
        self.refresh_btn.setEnabled(False)
        self.edit_btn.setEnabled(False)
        self.delete_btn.setEnabled(False)
        self._thread = DeleteThread(self.client, s["id"])
        self._thread.finished.connect(self._on_deleted)
        self._thread.error.connect(self._on_delete_error)
        self._thread.start()

    def _on_deleted(self, doc_id: str) -> None:
        self.refresh_btn.setEnabled(True)
        self.edit_btn.setEnabled(False)
        self.delete_btn.setEnabled(False)
        self.status.setText(f"Deleted {doc_id}.")
        self.refresh()

    def _on_delete_error(self, message: str) -> None:
        self.refresh_btn.setEnabled(True)
        self.edit_btn.setEnabled(True)
        self.delete_btn.setEnabled(True)
        self.status.setText(message)
        from PyQt6.QtWidgets import QMessageBox
        QMessageBox.critical(self, "Delete failed", message)
