"""
Question Reports widget: admin reviews reported questions,
marks them resolved or dismissed.
"""

from __future__ import annotations

from typing import Optional, List

from PyQt6.QtCore import Qt, QThread, pyqtSignal
from PyQt6.QtWidgets import (
    QWidget, QVBoxLayout, QHBoxLayout, QLabel, QPushButton,
    QTableWidget, QTableWidgetItem, QAbstractItemView, QHeaderView,
    QMessageBox, QComboBox,
)
from PyQt6.QtGui import QFont

from firebase_api import FirebaseClient, FirebaseError
from models import QuestionReport


class FetchReportsThread(QThread):
    finished = pyqtSignal(list)
    error = pyqtSignal(str)

    def __init__(self, client: FirebaseClient, status: Optional[str]) -> None:
        super().__init__()
        self.client = client
        self.status = status

    def run(self) -> None:
        try:
            docs = self.client.list_reports(self.status)
            self.finished.emit(docs)
        except FirebaseError as exc:
            self.error.emit(str(exc))
        except Exception as exc:
            self.error.emit(str(exc))


class QuestionReportsWidget(QWidget):
    """Admin queue for reviewing reported questions."""

    def __init__(self, client: FirebaseClient, parent=None) -> None:
        super().__init__(parent)
        self.client = client
        self._thread: Optional[QThread] = None
        self._build_ui()
        self.refresh()

    def _build_ui(self) -> None:
        layout = QVBoxLayout(self)

        self.title_label = QLabel("Question Report Queue")
        self.title_label.setFont(QFont("Segoe UI, Arial", 16, QFont.Weight.Bold))
        layout.addWidget(self.title_label)

        bar = QHBoxLayout()
        self.status_cb = QComboBox()
        self.status_cb.addItems(["open", "resolved", "dismissed", "all"])
        self.status_cb.currentTextChanged.connect(self._on_status_changed)
        bar.addWidget(QLabel("Status:"))
        bar.addWidget(self.status_cb)
        bar.addStretch()
        self.refresh_btn = QPushButton("Refresh")
        self.refresh_btn.clicked.connect(self.refresh)
        bar.addWidget(self.refresh_btn)
        layout.addLayout(bar)

        self.table = QTableWidget(0, 7)
        self.table.setHorizontalHeaderLabels([
            "Id", "Question Id", "Reported By", "Reason", "Comment", "Status", "Date"
        ])
        self.table.horizontalHeader().setSectionResizeMode(3, QHeaderView.ResizeMode.Stretch)
        self.table.horizontalHeader().setSectionResizeMode(4, QHeaderView.ResizeMode.Stretch)
        self.table.setEditTriggers(QAbstractItemView.EditTrigger.NoEditTriggers)
        self.table.setSelectionBehavior(QAbstractItemView.SelectionBehavior.SelectRows)
        layout.addWidget(self.table)

        btns = QHBoxLayout()
        self.resolve_btn = QPushButton("Mark Resolved")
        self.resolve_btn.clicked.connect(self._mark_resolved)
        self.dismiss_btn = QPushButton("Mark Dismissed")
        self.dismiss_btn.setStyleSheet("color: #b00020;")
        self.dismiss_btn.clicked.connect(self._mark_dismissed)
        btns.addWidget(self.resolve_btn)
        btns.addWidget(self.dismiss_btn)
        btns.addStretch()
        self.count_label = QLabel("0 reports")
        btns.addWidget(self.count_label)
        layout.addLayout(btns)

        self.status_label = QLabel("")
        layout.addWidget(self.status_label)

    def refresh(self) -> None:
        if self._thread and self._thread.isRunning():
            return
        status = self.status_cb.currentText()
        status = None if status == "all" else status
        self.status_label.setText("Fetching reports…")
        self.refresh_btn.setEnabled(False)
        self._thread = FetchReportsThread(self.client, status)
        self._thread.finished.connect(self._on_fetched)
        self._thread.error.connect(self._on_error)
        self._thread.start()

    def _on_status_changed(self, text: str) -> None:
        self.refresh()

    def _on_fetched(self, docs: list[dict]) -> None:
        self.refresh_btn.setEnabled(True)
        from models import QuestionReport
        reports = [QuestionReport.from_dict(d) for d in docs]
        self._fill_table(reports)
        self.status_label.setText(f"Showing {len(reports)} report(s).")

    def _on_error(self, message: str) -> None:
        self.refresh_btn.setEnabled(True)
        self.status_label.setText(message)
        from PyQt6.QtWidgets import QMessageBox
        QMessageBox.critical(self, "Fetch failed", message)

    def _fill_table(self, reports: List[QuestionReport]) -> None:
        self.table.setRowCount(0)
        for r in reports:
            row = self.table.rowCount()
            self.table.insertRow(row)
            self.table.setItem(row, 0, QTableWidgetItem(r.id))
            self.table.setItem(row, 1, QTableWidgetItem(r.questionId))
            self.table.setItem(row, 2, QTableWidgetItem(r.reportedByName or r.reportedBy))
            self.table.setItem(row, 3, QTableWidgetItem(r.reason))
            self.table.setItem(row, 4, QTableWidgetItem(r.comment))
            self.table.setItem(row, 5, QTableWidgetItem(r.status))
            self.table.setItem(row, 6, QTableWidgetItem(str(r.createdAtMs)))
            self.table.item(row, 0).setData(Qt.ItemDataRole.UserRole, r.id)

    def _selected_report_id(self) -> Optional[str]:
        sel = self.table.selectedItems()
        if not sel:
            return None
        return sel[0].data(Qt.ItemDataRole.UserRole)

    def _mark(self, status: str) -> None:
        rid = self._selected_report_id()
        if not rid:
            QMessageBox.warning(self, "No selection", "Please select a report first.")
            return
        from PyQt6.QtWidgets import QMessageBox
        confirm = QMessageBox.question(
            self, f"Mark {status}",
            f"Mark report {rid} as {status}?",
            QMessageBox.StandardButton.Yes | QMessageBox.StandardButton.No,
        )
        if confirm != QMessageBox.StandardButton.Yes:
            return
        from practice_set_manager import PracticeSetManager
        # We need the manager; it's not stored here. Use client directly.
        try:
            self.client.update_report(
                rid,
                {"status": status, "resolvedBy": self.client.local_id or "admin",
                 "resolvedAtMs": int(__import__("time").time() * 1000)},
            )
            self.status_label.setText(f"Report {rid} marked {status}.")
            self.refresh()
        except FirebaseError as exc:
            QMessageBox.critical(self, "Update failed", str(exc))

    def _mark_resolved(self) -> None:
        self._mark("resolved")

    def _mark_dismissed(self) -> None:
        self._mark("dismissed")
