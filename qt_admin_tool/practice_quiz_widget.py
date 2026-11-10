"""
Practice quiz widget: student takes a question set, answers MCQs,
gets instant feedback, and progress is saved offline-first.
"""

from __future__ import annotations

import time
from typing import Optional, List

from PyQt6.QtCore import Qt, QTimer, pyqtSignal
from PyQt6.QtWidgets import (
    QWidget, QVBoxLayout, QHBoxLayout, QLabel, QPushButton,
    QRadioButton, QButtonGroup, QScrollArea, QMessageBox,
    QFrame, QTextEdit, QProgressBar, QGroupBox,
)
from PyQt6.QtGui import QFont

from firebase_api import FirebaseClient, FirebaseError
from models import Question, QuestionReference, UserProgress
from practice_set_manager import PracticeSetManager


class PracticeQuizWidget(QWidget):
    """Quiz taking interface for a single practice set."""

    quiz_finished = pyqtSignal(dict)   # result dict

    def __init__(
        self,
        client: FirebaseClient,
        manager: PracticeSetManager,
        practice_set: dict,
        questions: List[Question],
        uid: str,
        display_name: str,
        parent=None,
    ) -> None:
        super().__init__(parent)
        self.client = client
        self.manager = manager
        self.practice_set = practice_set
        self.questions = questions
        self.uid = uid
        self.display_name = display_name
        self.set_id = practice_set.get("id", "")
        self.time_limit_minutes = practice_set.get("timeLimitMinutes", 0)

        self.current_index = 0
        self.answers: dict[int, int] = {}        # question_index -> selected_index
        self.start_time_ms = int(time.time() * 1000)
        self.timer = QTimer()
        self.timer.timeout.connect(self._tick)

        self._build_ui()
        self._load_question(0)
        self.timer.start(1000)

    # ------------------------------------------------------------------ ui

    def _build_ui(self) -> None:
        layout = QVBoxLayout(self)

        self.title_label = QLabel(self.practice_set.get("title", "Practice Set"))
        self.title_label.setFont(QFont("Segoe UI, Arial", 16, QFont.Weight.Bold))
        layout.addWidget(self.title_label)

        desc = QLabel(self.practice_set.get("description", ""))
        desc.setWordWrap(True)
        desc.setStyleSheet("color: #666;")
        layout.addWidget(desc)

        self.timer_label = QLabel("Time: --:--")
        self.timer_label.setFont(QFont("Segoe UI, Arial", 12, QFont.Weight.Bold))
        self.timer_label.setAlignment(Qt.AlignmentFlag.AlignRight)
        layout.addWidget(self.timer_label)

        self.progress_bar = QProgressBar()
        self.progress_bar.setRange(0, len(self.questions))
        self.progress_bar.setValue(0)
        layout.addWidget(self.progress_bar)

        self.question_frame = QFrame()
        self.question_frame.setFrameShape(QFrame.Shape.StyledPanel)
        q_layout = QVBoxLayout(self.question_frame)

        self.q_number_label = QLabel("Question 1 of N")
        self.q_number_label.setFont(QFont("Segoe UI, Arial", 12, QFont.Weight.Bold))
        q_layout.addWidget(self.q_number_label)

        self.q_text = QTextEdit()
        self.q_text.setReadOnly(True)
        self.q_text.setMaximumHeight(100)
        q_layout.addWidget(self.q_text)

        self.ref_label = QLabel()
        self.ref_label.setStyleSheet("color: #888; font-style: italic;")
        q_layout.addWidget(self.ref_label)

        self.option_group = QButtonGroup()
        self.option_group.setExclusive(True)
        self.option_buttons: List[QRadioButton] = []
        for i in range(4):
            rb = QRadioButton()
            self.option_group.addButton(rb, i)
            self.option_buttons.append(rb)
            q_layout.addWidget(rb)

        self.options_hint = QLabel("Select your answer above.")
        self.options_hint.setStyleSheet("color: #666; font-style: italic;")
        q_layout.addWidget(self.options_hint)

        layout.addWidget(self.question_frame)

        self.feedback_frame = QFrame()
        self.feedback_frame.setFrameShape(QFrame.Shape.StyledPanel)
        f_layout = QVBoxLayout(self.feedback_frame)

        self.feedback_title = QLabel("")
        self.feedback_title.setFont(QFont("Segoe UI, Arial", 12, QFont.Weight.Bold))
        f_layout.addWidget(self.feedback_title)

        self.feedback_text = QTextEdit()
        self.feedback_text.setReadOnly(True)
        self.feedback_text.setMaximumHeight(80)
        f_layout.addWidget(self.feedback_text)

        self.ref_feedback_label = QLabel()
        self.ref_feedback_label.setStyleSheet("color: #888; font-style: italic;")
        f_layout.addWidget(self.ref_feedback_label)

        self.report_btn = QPushButton("Report this question")
        self.report_btn.setStyleSheet("color: #b00020;")
        self.report_btn.clicked.connect(self._open_report)
        f_layout.addWidget(self.report_btn)

        self.next_btn = QPushButton("Next Question")
        self.next_btn.setDefault(True)
        self.next_btn.clicked.connect(self._next_question)
        f_layout.addWidget(self.next_btn)

        layout.addWidget(self.feedback_frame)
        self.feedback_frame.setVisible(False)

        bottom = QHBoxLayout()
        self.prev_btn = QPushButton("Previous")
        self.prev_btn.clicked.connect(self._prev_question)
        bottom.addWidget(self.prev_btn)
        bottom.addStretch()
        self.finish_btn = QPushButton("Finish Test")
        self.finish_btn.setStyleSheet("color: #b00020; font-weight: bold;")
        self.finish_btn.clicked.connect(self._finish_quiz)
        bottom.addWidget(self.finish_btn)
        layout.addLayout(bottom)

        self.status = QLabel("")
        layout.addWidget(self.status)

    # ------------------------------------------------------------------ question display

    def _load_question(self, index: int) -> None:
        if not (0 <= index < len(self.questions)):
            return
        self.current_index = index
        q = self.questions[index]

        self.q_number_label.setText(f"Question {index + 1} of {len(self.questions)}")
        self.progress_bar.setValue(index + 1)

        self.q_text.setPlainText(q.text)

        ref_parts = []
        if q.refChapter:
            ref_parts.append(f"Chapter: {q.refChapter}")
        if q.refPage:
            ref_parts.append(f"Page: {q.refPage}")
        if q.refQuestionId:
            ref_parts.append(f"Ref ID: {q.refQuestionId}")
        if q.reference:
            ref_parts.append(f"Source: {q.reference.source}")
            if q.reference.detail:
                ref_parts.append(f"Detail: {q.reference.detail}")
        if ref_parts:
            self.ref_label.setText(" | ".join(ref_parts))
            self.ref_label.setVisible(True)
        else:
            self.ref_label.setVisible(False)

        opts = q.options
        for i, rb in enumerate(self.option_buttons):
            if i < len(opts):
                rb.setText(f"{chr(65 + i)}. {opts[i]}")
                rb.setEnabled(True)
            else:
                rb.setText("")
                rb.setEnabled(False)

        prev = self.answers.get(self.current_index, -1)
        self.option_group.button(prev).setChecked(prev >= 0)

        self.feedback_frame.setVisible(False)
        self.next_btn.setVisible(False)
        self.report_btn.setVisible(False)

        self.prev_btn.setEnabled(self.current_index > 0)
        self.finish_btn.setEnabled(self.current_index == len(self.questions) - 1 and self._all_answered())

    def _get_selected(self) -> int:
        btn = self.option_group.checkedButton()
        if btn is None:
            return -1
        return self.option_group.id(btn)

    # ------------------------------------------------------------------ actions

    def _next_question(self) -> None:
        sel = self._get_selected()
        if sel < 0:
            QMessageBox.warning(self, "No selection", "Please select an option before continuing.")
            return
        self._record_answer(sel)
        if self.current_index + 1 < len(self.questions):
            self._load_question(self.current_index + 1)
        else:
            self._finish_quiz()

    def _prev_question(self) -> None:
        sel = self._get_selected()
        if sel >= 0:
            self._record_answer(sel)
        if self.current_index > 0:
            self._load_question(self.current_index - 1)

    def _record_answer(self, selected_index: int) -> None:
        q = self.questions[self.current_index]
        is_correct = selected_index == q.correctIndex
        self.answers[self.current_index] = selected_index

        self.manager.save_progress_locally(
            self.uid, self.set_id, q.id, selected_index, is_correct, 0
        )

        self._show_feedback(is_correct, q)

    def _show_feedback(self, is_correct: bool, q: Question) -> None:
        self.next_btn.setVisible(True)
        self.report_btn.setVisible(True)
        self.feedback_frame.setVisible(True)

        if is_correct:
            self.feedback_title.setText("✓ Correct!")
            self.feedback_title.setStyleSheet("color: #008000; font-weight: bold;")
        else:
            correct_opt = q.options[q.correctIndex] if q.correctIndex < len(q.options) else "?"
            self.feedback_title.setText(
                f"✗ Incorrect. Correct: {chr(65 + q.correctIndex)}. {correct_opt}"
            )
            self.feedback_title.setStyleSheet("color: #b00020; font-weight: bold;")

        self.feedback_text.setPlainText(q.explanation or "No explanation available.")

        ref_parts = []
        if q.refChapter:
            ref_parts.append(f"Chapter: {q.refChapter}")
        if q.refPage:
            ref_parts.append(f"Page: {q.refPage}")
        if q.reference:
            ref_parts.append(f"Source: {q.reference.source}")
            if q.reference.detail:
                ref_parts.append(f"Detail: {q.reference.detail}")
        if ref_parts:
            self.ref_feedback_label.setText("Reference: " + " | ".join(ref_parts))
            self.ref_feedback_label.setVisible(True)
        else:
            self.ref_feedback_label.setVisible(False)

    def _open_report(self) -> None:
        from PyQt6.QtWidgets import QDialog, QLabel, QComboBox, QTextEdit, QDialogButtonBox
        dlg = QDialog(self)
        dlg.setWindowTitle("Report this question")
        dlg.setMinimumWidth(400)
        v = QVBoxLayout(dlg)

        v.addWidget(QLabel("Question:"))
        q = self.questions[self.current_index]
        v.addWidget(QLabel(q.text[:100] + ("…" if len(q.text) > 100 else "")))

        v.addWidget(QLabel("Reason:"))
        reason_cb = QComboBox()
        reason_cb.addItems([
            "Wrong or disputed answer",
            "Bad or missing reference",
            "Language or translation issue",
            "Out of scope, duplicate, or unsafe",
        ])
        v.addWidget(reason_cb)

        v.addWidget(QLabel("Comment (optional but encouraged):"))
        comment = QTextEdit()
        comment.setMaximumHeight(80)
        comment.setPlaceholderText("What is wrong, and what should it be?")
        v.addWidget(comment)

        btns = QDialogButtonBox(QDialogButtonBox.StandardButton.Ok | QDialogButtonBox.StandardButton.Cancel)
        btns.accepted.connect(dlg.accept)
        btns.rejected.connect(dlg.reject)
        v.addWidget(btns)

        if dlg.exec() == QDialog.Code.Accepted:
            try:
                self.manager.submit_report(
                    question_id=q.id,
                    reported_by=self.uid,
                    reported_by_name=self.display_name,
                    reason=reason_cb.currentText(),
                    comment=comment.toPlainText(),
                )
                QMessageBox.information(self, "Report sent", "Your report has been submitted for admin review.")
            except FirebaseError as exc:
                QMessageBox.warning(self, "Report failed", str(exc))

    def _tick(self) -> None:
        elapsed_ms = int(time.time() * 1000) - self.start_time_ms
        elapsed_s = elapsed_ms // 1000
        mins = elapsed_s // 60
        secs = elapsed_s % 60
        self.timer_label.setText(f"Time: {mins:02d}:{secs:02d}")

        if self.time_limit_minutes > 0 and elapsed_s >= self.time_limit_minutes * 60:
            self.timer.stop()
            self._finish_quiz()

    def _finish_quiz(self) -> None:
        self.timer.stop()
        sel = self._get_selected()
        if sel >= 0 and self.current_index not in self.answers:
            self._record_answer(sel)

        self.manager.sync_progress_to_firestore(self.uid, self.set_id)

        result = self.manager.compute_set_results(self.uid, self.set_id, self.questions)

        try:
            self.manager.upsert_leaderboard_entry(
                uid=self.uid,
                display_name=self.display_name,
                set_id=self.set_id,
                score=result["score"],
                total_questions=result["totalQuestions"],
                accuracy=result["accuracy"],
                total_time=result["totalTimeSeconds"],
            )
        except FirebaseError:
            pass

        self.quiz_finished.emit(result)
        self.close()

    def closeEvent(self, event) -> None:
        self.timer.stop()
        event.accept()