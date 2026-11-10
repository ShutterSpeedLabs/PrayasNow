#!/usr/bin/env python3
"""
PrayasNow Qt admin tool — question writer/editor/uploader.

Requires (already installed in this environment):
    PyQt6>=6.5  requests

Usage:
    python qt_admin_tool/main.py

Firebase config is pre-filled from app/google-services.json
(project prayasnow-app-c8a0b). Sign in with an email/password that has an
admins/{uid} document in Firestore, otherwise writes will be denied by security
rules.
"""

from __future__ import annotations

import sys

from PyQt6.QtWidgets import QApplication

from firebase_api import FirebaseClient
from main_window import MainWindow


def main() -> int:
    app = QApplication(sys.argv)
    app.setApplicationName("PrayasNow Admin")
    client = FirebaseClient()
    win = MainWindow(client)
    win.show()
    return app.exec()


if __name__ == "__main__":
    sys.exit(main())
