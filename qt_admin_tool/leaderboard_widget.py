"""
Leaderboard widget: displays ranked users for a practice set or globally.
"""

from __future__ import annotations

from typing import Optional, List

from PyQt6.QtCore import Qt, QThread, pyqtSignal
from PyQt6.QtWidgets import (
    QWidget, QVBoxLayout, QHBoxLayout, QLabel, QPushButton,
    QTableWidget, QTableWidgetItem, QAbstractItemView, QHeaderView,
    QMessageBox,
)
from PyQt6.QtGui import QFont

from firebase_api import FirebaseClient, FirebaseError
from models import LeaderboardEntry


class FetchLeaderboardThread(QThread):
    finished = pyqtSignal(list)
    error = pyqtSignal(str)

    def __init__(self, client: FirebaseClient, set_id: Optional[str]) -> None:
        super().__init__()
        self.client = client
        self.set_id = set_id

    def run(self) -> None:
        try:
            docs = self.client.list_leaderboard(self.set_id)
            self.finished.emit(docs)
        except FirebaseError as exc:
            self.error.emit(str(exc))
        except Exception as exc:
            self.error.emit(str(exc))


class LeaderboardWidget(QWidget):
    """Display ranked users for a practice set or all-time global board."""

    def __init__(self, client: FirebaseClient, parent=None) -> None:
        super().__init__(parent)
        self.client = client
        self.set_id: Optional[str] = None
        self._thread: Optional[QThread] = None
        self._build_ui()

    def _build_ui(self) -> None:
        layout = QVBoxLayout(self)

        self.title_label = QLabel("Leaderboard")
        self.title_label.setFont(QFont("Segoe UI, Arial", 16, QFont.Weight.Bold))
        layout.addWidget(self.title_label)

        self.subtitle_label = QLabel("All-time leaderboard across all practice sets")
        self.subtitle_label.setStyleSheet("color: #666;")
        layout.addWidget(self.subtitle_label)

        self.refresh_btn = QPushButton("Refresh Leaderboard")
        self.refresh_btn.clicked.connect(self.refresh)
        layout.addWidget(self.refresh_btn)

        self.table = QTableWidget(0, 6)
        self.table.setHorizontalHeaderLabels([
            "Rank", "User", "Score", "Questions", "Accuracy", "Last Attempt"
        ])
        self.table.horizontalHeader().setSectionResizeMode(1, QHeaderView.ResizeMode.Stretch)
        self.table.setEditTriggers(QAbstractItemView.EditTrigger.NoEditTriggers)
        self.table.setSelectionBehavior(QAbstractItemView.SelectionBehavior.NoSelection)
        layout.addWidget(self.table)

        self.status = QLabel("")
        layout.addWidget(self.status)

    def set_set_id(self, set_id: Optional[str]) -> None:
        self.set_id = set_id
        if set_id:
            self.title_label.setText(f"Leaderboard — Set {set_id}")
            self.subtitle_label.setText("Ranking for this specific practice set")
        else:
            self.title_label.setText("Global Leaderboard")
            self.subtitle_label.setText("All-time leaderboard across all practice sets")
        self.refresh()

    def refresh(self) -> None:
        if self._thread and self._thread.isRunning():
            return
        self.status.setText("Fetching leaderboard…")
        self.refresh_btn.setEnabled(False)
        self._thread = FetchLeaderboardThread(self.client, self.set_id)
        self._thread.finished.connect(self._on_fetched)
        self._thread.error.connect(self._on_error)
        self._thread.start()

    def _on_fetched(self, docs: list[dict]) -> None:
        self.refresh_btn.setEnabled(True)
        entries = [LeaderboardEntry.from_dict(d) for d in docs]
        self._fill_table(entries)
        self.status.setText(f"Showing {len(entries)} leaderboard entry(ies).")

    def _on_error(self, message: str) -> None:
        self.refresh_btn.setEnabled(True)
        self.status.setText(message)
        from PyQt6.QtWidgets import QMessageBox
        QMessageBox.critical(self, "Leaderboard failed", message)

    def _fill_table(self, entries: List[LeaderboardEntry]) -> None:
        self.table.setRowCount(0)
        for rank, entry in enumerate(entries, start=1):
            r = self.table.rowCount()
            self.table.insertRow(r)
            self.table.setItem(r, 0, QTableWidgetItem(str(rank)))
            self.table.setItem(r, 1, QTableWidgetItem(entry.displayName or entry.uid))
            self.table.setItem(r, 2, QTableWidgetItem(str(entry.totalScore)))
            self.table.setItem(r, 3, QTableWidgetItem(str(entry.totalQuestions)))
            self.table.setItem(r, 4, QTableWidgetItem(f"{entry.accuracy:.1f}%"))
            self.table.setItem(r, 5, QTableWidgetItem(str(entry.lastAttemptAtMs)))
