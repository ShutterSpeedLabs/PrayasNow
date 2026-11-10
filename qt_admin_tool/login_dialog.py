"""
Firebase login dialog.

Authenticates via Firebase Auth REST (signInWithPassword / signUp) and stores the
ID token on the shared FirebaseClient so subsequent Firestore calls are authorised.
"""

from __future__ import annotations

from PyQt6.QtCore import Qt, QThread, pyqtSignal
from PyQt6.QtWidgets import (
    QDialog, QVBoxLayout, QHBoxLayout, QLabel, QLineEdit, QPushButton,
    QGroupBox, QFormLayout, QMessageBox, QCheckBox,
)
from PyQt6.QtGui import QFont

from firebase_api import FirebaseClient, DEFAULT_API_KEY, DEFAULT_PROJECT_ID, FirebaseError


class AuthThread(QThread):
    """Runs sign-in / sign-up off the GUI thread."""
    finished = pyqtSignal(object)   # AuthResult
    error = pyqtSignal(str)

    def __init__(self, client: FirebaseClient, mode: str, email: str, password: str) -> None:
        super().__init__()
        self.client = client
        self.mode = mode          # "signin" or "signup"
        self.email = email
        self.password = password

    def run(self) -> None:
        try:
            if self.mode == "signin":
                result = self.client.sign_in_with_password(self.email, self.password)
            else:
                result = self.client.sign_up(self.email, self.password)
            self.finished.emit(result)
        except FirebaseError as exc:
            self.error.emit(str(exc))
        except Exception as exc:  # network, etc.
            self.error.emit("Network error: %s" % exc)


class LoginDialog(QDialog):
    def __init__(self, client: FirebaseClient, parent=None) -> None:
        super().__init__(parent)
        self.client = client
        self.setWindowTitle("PrayasNow Admin — Firebase Sign In")
        self.setMinimumWidth(420)
        self._thread: Optional[AuthThread] = None
        self._build_ui()

    def _build_ui(self) -> None:
        layout = QVBoxLayout(self)

        title = QLabel("PrayasNow Admin")
        title.setFont(QFont("Segoe UI, Arial", 16, QFont.Weight.Bold))
        title.setAlignment(Qt.AlignmentFlag.AlignCenter)
        layout.addWidget(title)

        # Connection settings
        conn = QGroupBox("Firebase connection")
        form = QFormLayout(conn)
        self.api_key_edit = QLineEdit(DEFAULT_API_KEY)
        self.project_edit = QLineEdit(DEFAULT_PROJECT_ID)
        form.addRow("API key:", self.api_key_edit)
        form.addRow("Project id:", self.project_edit)
        layout.addWidget(conn)

        # Credentials
        creds = QGroupBox("Account")
        cform = QFormLayout(creds)
        self.email_edit = QLineEdit()
        self.email_edit.setPlaceholderText("you@example.com")
        self.pass_edit = QLineEdit()
        self.pass_edit.setEchoMode(QLineEdit.EchoMode.Password)
        self.pass_edit.setPlaceholderText("Password")
        self.remember_cb = QCheckBox("Remember email")
        cform.addRow("Email:", self.email_edit)
        cform.addRow("Password:", self.pass_edit)
        cform.addRow("", self.remember_cb)
        layout.addWidget(creds)

        # Buttons
        btn_row = QHBoxLayout()
        self.signin_btn = QPushButton("Sign in")
        self.signup_btn = QPushButton("Create account")
        self.signin_btn.setDefault(True)
        btn_row.addWidget(self.signin_btn)
        btn_row.addWidget(self.signup_btn)
        layout.addLayout(btn_row)

        self.status = QLabel("")
        self.status.setStyleSheet("color: #b00020;")
        layout.addWidget(self.status)

        self.signin_btn.clicked.connect(lambda: self._attempt("signin"))
        self.signup_btn.clicked.connect(lambda: self._attempt("signup"))
        self.pass_edit.returnPressed.connect(lambda: self._attempt("signin"))

    def _attempt(self, mode: str) -> None:
        if self._thread and self._thread.isRunning():
            return
        email = self.email_edit.text().strip()
        password = self.pass_edit.text()
        if not email or not password:
            self.status.setText("Enter email and password.")
            return
        # Rebuild client with current connection settings
        self.client = FirebaseClient(
            api_key=self.api_key_edit.text().strip() or DEFAULT_API_KEY,
            project_id=self.project_edit.text().strip() or DEFAULT_PROJECT_ID,
        )
        self.status.setText("Signing in…")
        self.signin_btn.setEnabled(False)
        self.signup_btn.setEnabled(False)
        self._thread = AuthThread(self.client, mode, email, password)
        self._thread.finished.connect(self._on_success)
        self._thread.error.connect(self._on_error)
        self._thread.start()

    def _on_success(self, result) -> None:
        self.signin_btn.setEnabled(True)
        self.signup_btn.setEnabled(True)
        self.status.setText("")
        self.accept()

    def _on_error(self, message: str) -> None:
        self.signin_btn.setEnabled(True)
        self.signup_btn.setEnabled(True)
        self.status.setText(message)
        QMessageBox.warning(self, "Sign-in failed", message)


from typing import Optional
