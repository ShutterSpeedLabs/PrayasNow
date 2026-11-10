"""
Main window: login gate, then a tabbed admin console.

Tabs:
  • Question bank  — fetch/list/search/delete questions from Firestore
  • Question import — create/edit single question (existing)
  • Bulk JSON import — paste/load JSON, validate unique ids, upload
  • Practice sets — admin creates question sets; students take quizzes
  • Leaderboard — per-set and global rankings
  • Reported questions — admin review queue

All writes go through Firebase Auth (ID token) + Firestore REST.
"""

from __future__ import annotations

from typing import Optional

from PyQt6.QtCore import Qt
from PyQt6.QtWidgets import (
    QMainWindow, QWidget, QVBoxLayout, QTabWidget, QLabel, QHBoxLayout,
    QPushButton, QMessageBox, QStatusBar,
)
from PyQt6.QtGui import QFont

from firebase_api import FirebaseClient, FirebaseError
from login_dialog import LoginDialog
from question_list import QuestionList
from question_editor import QuestionEditor
from json_import import JsonImport
from practice_set_list_widget import PracticeSetList
from practice_set_editor_widget import PracticeSetEditor
from practice_quiz_widget import PracticeQuizWidget
from leaderboard_widget import LeaderboardWidget
from question_reports_widget import QuestionReportsWidget
from practice_set_manager import PracticeSetManager


class MainWindow(QMainWindow):
    def __init__(self, client: FirebaseClient) -> None:
        super().__init__()
        self.client = client
        self.setWindowTitle("PrayasNow Admin — Question Manager")
        self.resize(1200, 800)

        self._logged_in = False
        self.manager = PracticeSetManager(client)
        self._build_shell()
        self._show_login()

    def _build_shell(self) -> None:
        central = QWidget()
        self.setCentralWidget(central)
        lay = QVBoxLayout(central)

        top = QHBoxLayout()
        self.user_label = QLabel("Not signed in")
        self.user_label.setFont(QFont("Segoe UI, Arial", 10, QFont.Weight.Bold))
        top.addWidget(self.user_label)
        top.addStretch()
        self.logout_btn = QPushButton("Sign out")
        self.logout_btn.setVisible(False)
        self.logout_btn.clicked.connect(self._logout)
        top.addWidget(self.logout_btn)
        lay.addLayout(top)

        self.tabs = QTabWidget()
        self.tabs.setVisible(False)

        self.list_tab = QuestionList(self.client)
        self.editor_tab = QuestionEditor(self.client)
        self.import_tab = JsonImport(self.client)
        self.set_list_tab = PracticeSetList(self.client)
        self.set_editor_tab = PracticeSetEditor(self.client, self.manager,
                                                self.client.local_id or "",
                                                self.client.email or "user")
        self.quiz_tab = PracticeQuizWidget(self.client, self.manager,
                                           {}, [], self.client.local_id or "",
                                           self.client.email or "user")
        self.leaderboard_tab = LeaderboardWidget(self.client)
        self.reports_tab = QuestionReportsWidget(self.client)

        self.tabs.addTab(self.list_tab, "Question bank")
        self.tabs.addTab(self.editor_tab, "Editor")
        self.tabs.addTab(self.import_tab, "Bulk JSON import")
        self.tabs.addTab(self.set_list_tab, "Practice sets")
        self.tabs.addTab(self.set_editor_tab, "Set editor")
        self.tabs.addTab(self.quiz_tab, "Take quiz")
        self.tabs.addTab(self.leaderboard_tab, "Leaderboard")
        self.tabs.addTab(self.reports_tab, "Reported questions")

        self.list_tab.edit_requested.connect(self._open_editor)
        self.import_tab.imported.connect(self.list_tab.refresh)
        self.set_list_tab.edit_requested.connect(self._load_set_for_editing)
        self.set_editor_tab.set_saved.connect(self.set_list_tab.refresh)
        self.quiz_tab.quiz_finished.connect(self._quiz_finished)

        lay.addWidget(self.tabs)

        self.status = QStatusBar()
        self.setStatusBar(self.status)
        self.status.showMessage("Ready")

    def _show_login(self) -> None:
        from login_dialog import LoginDialog
        dlg = LoginDialog(self.client, self)
        if dlg.exec():
            self._logged_in = True
            self.user_label.setText("Signed in as %s" % (self.client.email or "user"))
            self.logout_btn.setVisible(True)
            self.tabs.setVisible(True)
            self.status.showMessage("Signed in — Firebase Auth ID token active")
            self.list_tab.refresh()
            self.set_list_tab.refresh()
        else:
            self.close()

    def _logout(self) -> None:
        self.client.id_token = None
        self.client.local_id = None
        self.client.email = None
        self._logged_in = False
        self.user_label.setText("Not signed in")
        self.logout_btn.setVisible(False)
        self.tabs.setVisible(False)
        self.status.showMessage("Signed out")
        self._show_login()

    def _open_editor(self, question) -> None:
        self.editor_tab.load_question(question)
        self.tabs.setCurrentWidget(self.editor_tab)

    def _load_set_for_editing(self, pset: dict) -> None:
        self.set_editor_tab.load_set_for_editing(pset)
        self.tabs.setCurrentWidget(self.set_editor_tab)

    def _quiz_finished(self, result: dict) -> None:
        from PyQt6.QtWidgets import QMessageBox
        QMessageBox.information(
            self, "Quiz Complete",
            f"Quiz finished!\n"
            f"Score: {result['correct']} / {result['totalQuestions']}\n"
            f"Accuracy: {result['accuracy']:.1f}%\n"
            f"Time: {result['totalTimeSeconds']} seconds"
        )
        self.leaderboard_tab.refresh()
        self.tabs.setCurrentWidget(self.leaderboard_tab)