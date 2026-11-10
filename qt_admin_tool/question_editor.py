"""
Single-question create / edit form.

Mirrors the Android Question model exactly: id, testId, examId, sectionId,
options, correctOptionIndex, explanation, points, topic, difficulty, imageUrl,
reference, Hindi fields, etc.
"""

from __future__ import annotations

from typing import Optional

from PyQt6.QtCore import Qt, QThread, pyqtSignal
from PyQt6.QtWidgets import (
    QWidget, QVBoxLayout, QHBoxLayout, QLabel, QLineEdit, QTextEdit,
    QPushButton, QSpinBox, QComboBox, QDoubleSpinBox, QTableWidget,
    QTableWidgetItem, QAbstractItemView, QMessageBox, QGroupBox, QFormLayout,
    QScrollArea, QCheckBox, QHeaderView,
)
from PyQt6.QtGui import QFont

from firebase_api import FirebaseClient, FirebaseError
from models import Question, QuestionReference, EXAM_CATEGORIES, TEST_TYPES, REFERENCE_SOURCES


class UploadThread(QThread):
    finished = pyqtSignal(dict)
    error = pyqtSignal(str)

    def __init__(self, client: FirebaseClient, doc: dict) -> None:
        super().__init__()
        self.client = client
        self.doc = doc

    def run(self) -> None:
        try:
            resp = self.client.set_document("questions", self.doc["id"], self.doc, merge=False)
            self.finished.emit(resp)
        except FirebaseError as exc:
            self.error.emit(str(exc))
        except Exception as exc:
            self.error.emit("Upload error: %s" % exc)


class DeleteThread(QThread):
    finished = pyqtSignal(str)   # document id
    error = pyqtSignal(str)

    def __init__(self, client: FirebaseClient, doc_id: str) -> None:
        super().__init__()
        self.client = client
        self.doc_id = doc_id

    def run(self) -> None:
        try:
            self.client.delete_document("questions", self.doc_id)
            self.finished.emit(self.doc_id)
        except FirebaseError as exc:
            self.error.emit(str(exc))
        except Exception as exc:
            self.error.emit("Delete error: %s" % exc)


class QuestionEditor(QWidget):
    """Editor for one question. Emits saved(Question) when uploaded successfully."""

    saved = pyqtSignal(object)
    deleted = pyqtSignal(str)

    def __init__(self, client: FirebaseClient, parent=None) -> None:
        super().__init__(parent)
        self.client = client
        self.question: Optional[Question] = None
        self._thread: Optional[UploadThread | DeleteThread] = None
        self._build_ui()
        self.clear()

    # ------------------------------------------------------------------ ui

    def _build_ui(self) -> None:
        outer = QVBoxLayout(self)
        scroll = QScrollArea()
        scroll.setWidgetResizable(True)
        page = QWidget()
        form = QVBoxLayout(page)

        header = QLabel("Question")
        header.setFont(QFont("Segoe UI, Arial", 13, QFont.Weight.Bold))
        form.addWidget(header)

        # Identity
        ident = QGroupBox("Identity")
        iform = QFormLayout(ident)
        self.id_edit = QLineEdit()
        self.test_id_edit = QLineEdit()
        self.exam_id_edit = QLineEdit()
        self.section_id_edit = QLineEdit()
        self.section_name_edit = QLineEdit()
        iform.addRow("Question id *:", self.id_edit)
        iform.addRow("testId *:", self.test_id_edit)
        iform.addRow("examId *:", self.exam_id_edit)
        iform.addRow("sectionId *:", self.section_id_edit)
        iform.addRow("sectionName *:", self.section_name_edit)
        form.addWidget(ident)

        # Prompt & options
        prompt = QGroupBox("Prompt & options")
        pform = QFormLayout(prompt)
        self.text_edit = QTextEdit()
        self.text_edit.setMaximumHeight(90)
        pform.addRow("Question text *:", self.text_edit)

        # Options table
        self.options_table = QTableWidget(0, 2)
        self.options_table.setHorizontalHeaderLabels(["Option", "Correct?"])
        self.options_table.horizontalHeader().setSectionResizeMode(0, QHeaderView.ResizeMode.Stretch)
        self.options_table.setSelectionBehavior(QAbstractItemView.SelectionBehavior.SelectRows)
        pform.addRow("Options *:", self.options_table)

        opt_btns = QHBoxLayout()
        self.add_opt_btn = QPushButton("Add option")
        self.rem_opt_btn = QPushButton("Remove selected")
        self.add_opt_btn.clicked.connect(self._add_option)
        self.rem_opt_btn.clicked.connect(self._remove_option)
        opt_btns.addWidget(self.add_opt_btn)
        opt_btns.addWidget(self.rem_opt_btn)
        opt_btns.addStretch()
        pform.addRow("", opt_btns)

        self.correct_spin = QSpinBox()
        self.correct_spin.setMinimum(0)
        self.correct_spin.setMaximum(1000)
        pform.addRow("Correct option index *:", self.correct_spin)
        form.addWidget(prompt)

        # Scoring / metadata
        meta = QGroupBox("Scoring & metadata")
        mform = QFormLayout(meta)
        self.points_spin = QSpinBox()
        self.points_spin.setRange(1, 1000)
        self.points_spin.setValue(1)
        self.topic_edit = QLineEdit()
        self.difficulty_combo = QComboBox()
        self.difficulty_combo.addItems(["EASY", "MEDIUM", "HARD"])
        self.order_spin = QSpinBox()
        self.order_spin.setRange(0, 100000)
        self.active_cb = QCheckBox("Active (visible to students)")
        self.active_cb.setChecked(True)
        mform.addRow("Points *:", self.points_spin)
        mform.addRow("Topic:", self.topic_edit)
        mform.addRow("Difficulty:", self.difficulty_combo)
        mform.addRow("Order index:", self.order_spin)
        mform.addRow("", self.active_cb)
        form.addWidget(meta)

        # Explanation
        expl = QGroupBox("Explanation & reference")
        eform = QFormLayout(expl)
        self.explanation_edit = QTextEdit()
        self.explanation_edit.setMaximumHeight(80)
        eform.addRow("Explanation:", self.explanation_edit)
        self.image_url_edit = QLineEdit()
        self.image_url_edit.setPlaceholderText("https://example.com/image.png")
        eform.addRow("Image URL (http(s)):", self.image_url_edit)
        self.ref_source_combo = QComboBox()
        self.ref_source_combo.addItems(REFERENCE_SOURCES)
        self.ref_source_edit = QLineEdit()
        self.ref_detail_edit = QLineEdit()
        self.ref_locator_edit = QLineEdit()
        self.ref_year_spin = QSpinBox()
        self.ref_year_spin.setRange(0, 2100)
        self.ref_url_edit = QLineEdit()
        self.ref_date_edit = QLineEdit()
        self.ref_date_edit.setPlaceholderText("yyyy-MM-dd")
        eform.addRow("Reference source:", self.ref_source_combo)
        eform.addRow("Source / book / board:", self.ref_source_edit)
        eform.addRow("Chapter / section / paper:", self.ref_detail_edit)
        eform.addRow("Locator (page / q no.):", self.ref_locator_edit)
        eform.addRow("Year:", self.ref_year_spin)
        eform.addRow("Reference URL:", self.ref_url_edit)
        eform.addRow("Date (yyyy-MM-dd):", self.ref_date_edit)
        form.addWidget(expl)

        # Hindi copy
        hindi = QGroupBox("Hindi copy (optional)")
        hform = QFormLayout(hindi)
        self.text_hi_edit = QLineEdit()
        self.options_hi_edit = QLineEdit()
        self.options_hi_edit.setPlaceholderText("comma-separated Hindi options")
        self.explanation_hi_edit = QLineEdit()
        hform.addRow("textHi:", self.text_hi_edit)
        hform.addRow("optionsHi:", self.options_hi_edit)
        hform.addRow("explanationHi:", self.explanation_hi_edit)
        form.addWidget(hindi)

        # Action buttons
        act = QHBoxLayout()
        self.save_btn = QPushButton("Save to Firestore")
        self.save_btn.setDefault(True)
        self.delete_btn = QPushButton("Delete from Firestore")
        self.delete_btn.setStyleSheet("color: #b00020;")
        self.clear_btn = QPushButton("Clear form")
        act.addWidget(self.save_btn)
        act.addWidget(self.delete_btn)
        act.addWidget(self.clear_btn)
        act.addStretch()
        form.addLayout(act)

        self.status = QLabel("")
        self.status.setStyleSheet("color: #b00020;")
        form.addWidget(self.status)

        scroll.setWidget(page)
        outer.addWidget(scroll)

        self.save_btn.clicked.connect(self._save)
        self.delete_btn.clicked.connect(self._delete)
        self.clear_btn.clicked.connect(self.clear)
        self.ref_source_combo.currentTextChanged.connect(self._on_ref_source_changed)

    # ------------------------------------------------------------------ actions

    def clear(self) -> None:
        self.question = None
        self.id_edit.clear()
        self.test_id_edit.clear()
        self.exam_id_edit.clear()
        self.section_id_edit.clear()
        self.section_name_edit.clear()
        self.text_edit.clear()
        self.options_table.setRowCount(0)
        self.correct_spin.setValue(0)
        self.points_spin.setValue(1)
        self.topic_edit.clear()
        self.difficulty_combo.setCurrentText("MEDIUM")
        self.order_spin.setValue(0)
        self.active_cb.setChecked(True)
        self.explanation_edit.clear()
        self.image_url_edit.clear()
        self.ref_source_combo.setCurrentText("AUTHORED")
        self.ref_source_edit.clear()
        self.ref_detail_edit.clear()
        self.ref_locator_edit.clear()
        self.ref_year_spin.setValue(0)
        self.ref_url_edit.clear()
        self.ref_date_edit.clear()
        self.text_hi_edit.clear()
        self.options_hi_edit.clear()
        self.explanation_hi_edit.clear()
        self.status.setText("")
        self.delete_btn.setEnabled(False)
        self._update_option_rows()

    def load_question(self, question: Question) -> None:
        self.question = question
        self.id_edit.setText(question.id)
        self.id_edit.setEnabled(False)
        self.test_id_edit.setText(question.testId)
        self.exam_id_edit.setText(question.examId)
        self.section_id_edit.setText(question.sectionId)
        self.section_name_edit.setText(question.sectionName)
        self.text_edit.setPlainText(question.text)
        self.options_table.setRowCount(0)
        for opt in question.options:
            self._add_option(opt)
        self.correct_spin.setValue(question.correctIndex)
        self.points_spin.setValue(question.points)
        self.topic_edit.setText(question.topic)
        self.difficulty_combo.setCurrentText(question.difficulty)
        self.order_spin.setValue(question.orderIndex)
        self.active_cb.setChecked(question.isActive)
        self.explanation_edit.setPlainText(question.explanation)
        self.image_url_edit.setText(question.imageUrl)
        if question.reference:
            self.ref_source_combo.setCurrentText(question.reference.sourceType)
            self.ref_source_edit.setText(question.reference.source)
            self.ref_detail_edit.setText(question.reference.detail)
            self.ref_locator_edit.setText(question.reference.locator)
            self.ref_year_spin.setValue(question.reference.year)
            self.ref_url_edit.setText(question.reference.url)
            self.ref_date_edit.setText(question.reference.date)
        else:
            self.ref_source_combo.setCurrentText("AUTHORED")
        self.text_hi_edit.setText(question.textHi)
        self.options_hi_edit.setText(", ".join(question.optionsHi))
        self.explanation_hi_edit.setText(question.explanationHi)
        self.status.setText("")
        self.delete_btn.setEnabled(True)

    def _add_option(self, text: str = "") -> None:
        row = self.options_table.rowCount()
        self.options_table.insertRow(row)
        item = QTableWidgetItem(text)
        self.options_table.setItem(row, 0, item)
        cb = QCheckBox()
        cb.setChecked(False)
        self.options_table.setCellWidget(row, 1, cb)
        self._update_correct_max()

    def _remove_option(self) -> None:
        row = self.options_table.currentRow()
        if row >= 0:
            self.options_table.removeRow(row)
            self._update_correct_max()

    def _update_option_rows(self) -> None:
        self.correct_spin.setMaximum(max(0, self.options_table.rowCount() - 1))

    def _update_correct_max(self) -> None:
        self._update_option_rows()

    def _on_ref_source_changed(self, text: str) -> None:
        # AUTHORED references need no source; other types expect one.
        pass

    def _collect(self) -> Question:
        options = []
        for row in range(self.options_table.rowCount()):
            item = self.options_table.item(row, 0)
            options.append(item.text().strip() if item else "")
        correct_cb = None
        correct_index = self.correct_spin.value()
        ref = None
        src_type = self.ref_source_combo.currentText()
        if src_type != "AUTHORED" or self.ref_source_edit.text().strip() or \
           self.ref_detail_edit.text().strip() or self.ref_locator_edit.text().strip() or \
           self.ref_url_edit.text().strip() or self.ref_date_edit.text().strip() or \
           self.ref_year_spin.value() > 0:
            ref = QuestionReference(
                sourceType=src_type,
                source=self.ref_source_edit.text().strip(),
                detail=self.ref_detail_edit.text().strip(),
                locator=self.ref_locator_edit.text().strip(),
                year=self.ref_year_spin.value(),
                url=self.ref_url_edit.text().strip(),
                date=self.ref_date_edit.text().strip(),
            )
        q = Question(
            id=self.id_edit.text().strip(),
            testId=self.test_id_edit.text().strip(),
            examId=self.exam_id_edit.text().strip(),
            sectionId=self.section_id_edit.text().strip(),
            sectionName=self.section_name_edit.text().strip(),
            text=self.text_edit.toPlainText().strip(),
            options=options,
            correctIndex=correct_index,
            explanation=self.explanation_edit.toPlainText().strip(),
            points=self.points_spin.value(),
            topic=self.topic_edit.text().strip(),
            difficulty=self.difficulty_combo.currentText(),
            orderIndex=self.order_spin.value(),
            isActive=self.active_cb.isChecked(),
            textHi=self.text_hi_edit.text().strip(),
            optionsHi=[o.strip() for o in self.options_hi_edit.text().split(",") if o.strip()],
            explanationHi=self.explanation_hi_edit.text().strip(),
            reference=ref,
            imageUrl=self.image_url_edit.text().strip(),
        )
        return q

    def _save(self) -> None:
        if self._thread and self._thread.isRunning():
            return
        q = self._collect()
        errors = q.validate()
        if errors:
            self.status.setText(" • ".join(errors))
            QMessageBox.warning(self, "Validation errors", "\n".join(errors))
            return
        self.status.setText("Uploading…")
        self.save_btn.setEnabled(False)
        self.delete_btn.setEnabled(False)
        doc = q.to_dict()
        doc["updatedAtMs"] = int(__import__("time").time() * 1000)
        self._thread = UploadThread(self.client, doc)
        self._thread.finished.connect(self._on_uploaded)
        self._thread.error.connect(self._on_upload_error)
        self._thread.start()

    def _on_uploaded(self, resp: dict) -> None:
        self.save_btn.setEnabled(True)
        self.delete_btn.setEnabled(True)
        self.status.setText("Saved to Firestore.")
        if self.question:
            self.question = self._collect()
        self.saved.emit(self.question or self._collect())

    def _on_upload_error(self, message: str) -> None:
        self.save_btn.setEnabled(True)
        self.delete_btn.setEnabled(True)
        self.status.setText(message)
        QMessageBox.critical(self, "Upload failed", message)

    def _delete(self) -> None:
        if not self.question or not self.question.id:
            return
        confirm = QMessageBox.question(
            self, "Delete question",
            "Delete question '%s' (%s) from Firestore? This cannot be undone."
            % (self.question.text[:40], self.question.id),
            QMessageBox.StandardButton.Yes | QMessageBox.StandardButton.No,
        )
        if confirm != QMessageBox.StandardButton.Yes:
            return
        if self._thread and self._thread.isRunning():
            return
        self.status.setText("Deleting…")
        self.save_btn.setEnabled(False)
        self.delete_btn.setEnabled(False)
        self._thread = DeleteThread(self.client, self.question.id)
        self._thread.finished.connect(self._on_deleted)
        self._thread.error.connect(self._on_delete_error)
        self._thread.start()

    def _on_deleted(self, doc_id: str) -> None:
        self.save_btn.setEnabled(True)
        self.delete_btn.setEnabled(True)
        self.status.setText("Deleted %s." % doc_id)
        self.deleted.emit(doc_id)
        self.clear()

    def _on_delete_error(self, message: str) -> None:
        self.save_btn.setEnabled(True)
        self.delete_btn.setEnabled(True)
        self.status.setText(message)
        QMessageBox.critical(self, "Delete failed", message)
