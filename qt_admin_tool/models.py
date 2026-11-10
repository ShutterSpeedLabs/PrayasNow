"""
Data models mirroring the Android app's domain model plus the new
Practice Set / Question Report / User Progress / PYQ section system
for the Qt admin tool.
"""

from __future__ import annotations

from dataclasses import dataclass, field, asdict
from typing import Optional, List


EXAM_CATEGORIES = ["SCHOOL", "COMPETITIVE", "CURRENT_AFFAIRS", "PREVIOUS_YEAR"]
TEST_TYPES = ["FULL_MOCK", "SECTIONAL", "PREVIOUS_YEAR", "DAILY_QUIZ", "PRACTICE"]
REFERENCE_SOURCES = ["AUTHORED", "NCERT", "PREVIOUS_YEAR", "BOOK", "WEB"]
SECTION_STATUS = ["PENDING", "APPROVED", "DISABLED"]


# ============================================================================
# EXISTING DOMAIN MODELS
# ============================================================================

@dataclass
class QuestionReference:
    sourceType: str = "AUTHORED"
    source: str = ""
    detail: str = ""
    locator: str = ""
    year: int = 0
    url: str = ""
    date: str = ""

    @classmethod
    def from_dict(cls, d: dict) -> "QuestionReference":
        return cls(
            sourceType=d.get("sourceType", "AUTHORED"),
            source=d.get("source", ""),
            detail=d.get("detail", ""),
            locator=d.get("locator", ""),
            year=int(d.get("year", 0) or 0),
            url=d.get("url", ""),
            date=d.get("date", ""),
        )

    def to_dict(self) -> dict:
        return asdict(self)


@dataclass
class Question:
    id: str = ""
    testId: str = ""
    examId: str = ""
    sectionId: str = ""
    sectionName: str = ""
    text: str = ""
    options: list[str] = field(default_factory=list)
    correctIndex: int = 0
    explanation: str = ""
    points: int = 1
    topic: str = ""
    difficulty: str = "MEDIUM"
    orderIndex: int = 0
    isActive: bool = True
    textHi: str = ""
    optionsHi: list[str] = field(default_factory=list)
    explanationHi: str = ""
    reference: Optional[QuestionReference] = None
    imageUrl: str = ""
    refChapter: str = ""
    refPage: str = ""
    refQuestionId: str = ""
    isPYQ: bool = False

    @classmethod
    def from_dict(cls, d: dict) -> "Question":
        ref = None
        if d.get("reference"):
            ref = QuestionReference.from_dict(d["reference"])
        return cls(
            id=d.get("id", ""),
            testId=d.get("testId", ""),
            examId=d.get("examId", ""),
            sectionId=d.get("sectionId", ""),
            sectionName=d.get("sectionName", ""),
            text=d.get("text", ""),
            options=list(d.get("options", [])),
            correctIndex=int(d.get("correctOptionIndex", d.get("correctIndex", 0)) or 0),
            explanation=d.get("explanation", ""),
            points=int(d.get("points", 1) or 1),
            topic=d.get("topic", ""),
            difficulty=d.get("difficulty", "MEDIUM"),
            orderIndex=int(d.get("orderIndex", 0) or 0),
            isActive=bool(d.get("isActive", True)),
            textHi=d.get("textHi", ""),
            optionsHi=list(d.get("optionsHi", [])),
            explanationHi=d.get("explanationHi", ""),
            reference=ref,
            imageUrl=d.get("imageUrl", ""),
            refChapter=d.get("refChapter", ""),
            refPage=d.get("refPage", ""),
            refQuestionId=d.get("refQuestionId", ""),
            isPYQ=bool(d.get("isPYQ", False)),
        )

    def to_dict(self) -> dict:
        d = asdict(self)
        d["correctOptionIndex"] = self.correctIndex
        del d["correctIndex"]
        if self.reference:
            d["reference"] = self.reference.to_dict()
        else:
            d["reference"] = None
        return d

    def validate(self) -> list[str]:
        errors: list[str] = []
        if not self.id.strip():
            errors.append("Question id is required.")
        if not self.testId.strip():
            errors.append("testId is required.")
        if not self.examId.strip():
            errors.append("examId is required.")
        if not self.sectionId.strip():
            errors.append("sectionId is required.")
        if not self.text.strip():
            errors.append("Question text is required.")
        if len(self.options) < 2:
            errors.append("At least 2 options are required.")
        if any(not o.strip() for o in self.options):
            errors.append("All options must be non-empty.")
        if len(set(o.strip().lower() for o in self.options)) != len(self.options):
            errors.append("Options must be unique (case-insensitive).")
        if not (0 <= self.correctIndex < len(self.options)):
            errors.append(
                "Correct index %d out of range for %d options."
                % (self.correctIndex, len(self.options))
            )
        try:
            pts = int(self.points)
            if pts < 1:
                errors.append("Points must be >= 1.")
        except (TypeError, ValueError):
            errors.append("Points must be a whole number.")
        if self.imageUrl and not (
            self.imageUrl.startswith("http://") or self.imageUrl.startswith("https://")
        ):
            errors.append("imageUrl must start with http:// or https://.")
        return errors

    def is_takeable(self) -> bool:
        return len(self.options) >= 2 and 0 <= self.correctIndex < len(self.options)


@dataclass
class TestSection:
    id: str = ""
    name: str = "General"
    subjectName: str = ""
    isApproved: bool = False  # NEW: admin approval required before students see

    @classmethod
    def from_dict(cls, d: dict) -> "TestSection":
        return cls(
            id=d.get("id", ""),
            name=d.get("name", "General"),
            subjectName=d.get("subjectName", ""),
            isApproved=bool(d.get("isApproved", False)),
        )

    def to_dict(self) -> dict:
        return asdict(self)


@dataclass
class Test:
    id: str = ""
    examId: str = ""
    title: str = ""
    description: str = ""
    type: str = "PRACTICE"
    durationMinutes: int = 0
    negativeMarkingPercent: int = 0
    sections: list[TestSection] = field(default_factory=list)
    questionCount: int = 0
    maxMarks: int = 0
    difficulty: str = "MEDIUM"
    isPublished: bool = True
    isActive: bool = True
    isPYQ: bool = False  # NEW: Previous Year Question paper flag
    customNegativeMarkingPercent: Optional[int] = None  # NEW: PYQ custom override
    customDurationMinutes: Optional[int] = None  # NEW: PYQ custom duration
    scheduledForMs: Optional[int] = None
    sortOrder: int = 0
    titleHi: str = ""
    descriptionHi: str = ""

    @classmethod
    def from_dict(cls, d: dict) -> "Test":
        return cls(
            id=d.get("id", ""),
            examId=d.get("examId", ""),
            title=d.get("title", ""),
            description=d.get("description", ""),
            type=d.get("type", "PRACTICE"),
            durationMinutes=int(d.get("durationMinutes", 0) or 0),
            negativeMarkingPercent=int(d.get("negativeMarkingPercent", 0) or 0),
            sections=[TestSection.from_dict(s) for s in d.get("sections", [])],
            questionCount=int(d.get("questionCount", 0) or 0),
            maxMarks=int(d.get("maxMarks", 0) or 0),
            difficulty=d.get("difficulty", "MEDIUM"),
            isPublished=bool(d.get("isPublished", True)),
            isActive=bool(d.get("isActive", True)),
            isPYQ=bool(d.get("isPYQ", False)),
            customNegativeMarkingPercent=int(d["customNegativeMarkingPercent"]) if d.get("customNegativeMarkingPercent") is not None else None,
            customDurationMinutes=int(d["customDurationMinutes"]) if d.get("customDurationMinutes") is not None else None,
            scheduledForMs=int(d["scheduledForMs"]) if d.get("scheduledForMs") is not None else None,
            sortOrder=int(d.get("sortOrder", 0) or 0),
            titleHi=d.get("titleHi", ""),
            descriptionHi=d.get("descriptionHi", ""),
        )

    def to_dict(self) -> dict:
        d = asdict(self)
        d["sections"] = [s.to_dict() for s in self.sections]
        return d


@dataclass
class Exam:
    id: str = ""
    name: str = ""
    shortName: str = ""
    description: str = ""
    category: str = "COMPETITIVE"
    groupName: str = ""
    iconName: str = "quiz"
    color: str = "#156C4B"
    sortOrder: int = 0
    isActive: bool = True

    @classmethod
    def from_dict(cls, d: dict) -> "Exam":
        return cls(
            id=d.get("id", ""),
            name=d.get("name", ""),
            shortName=d.get("shortName", ""),
            description=d.get("description", ""),
            category=d.get("category", "COMPETITIVE"),
            groupName=d.get("groupName", ""),
            iconName=d.get("iconName", "quiz"),
            color=d.get("color", "#156C4B"),
            sortOrder=int(d.get("sortOrder", 0) or 0),
            isActive=bool(d.get("isActive", True)),
        )

    def to_dict(self) -> dict:
        return asdict(self)


# ============================================================================
# NEW: Practice Set / Question Report / User Progress models
# ============================================================================

@dataclass
class PracticeReference:
    sourceType: str = "AUTHORED"
    source: str = ""
    detail: str = ""
    locator: str = ""
    year: int = 0
    url: str = ""
    date: str = ""

    @classmethod
    def from_dict(cls, d: dict) -> "PracticeReference":
        return cls(
            sourceType=d.get("sourceType", "AUTHORED"),
            source=d.get("source", ""),
            detail=d.get("detail", ""),
            locator=d.get("locator", ""),
            year=int(d.get("year", 0) or 0),
            url=d.get("url", ""),
            date=d.get("date", ""),
        )

    def to_dict(self) -> dict:
        return asdict(self)


@dataclass
class PracticeQuestion:
    id: str = ""
    testId: str = ""
    examId: str = ""
    sectionId: str = ""
    sectionName: str = ""
    text: str = ""
    options: list[str] = field(default_factory=list)
    correctIndex: int = 0
    explanation: str = ""
    points: int = 1
    topic: str = ""
    difficulty: str = "MEDIUM"
    orderIndex: int = 0
    isActive: bool = True
    textHi: str = ""
    optionsHi: list[str] = field(default_factory=list)
    explanationHi: str = ""
    reference: Optional[PracticeReference] = None
    imageUrl: str = ""
    refChapter: str = ""
    refPage: str = ""
    refQuestionId: str = ""
    isPYQ: bool = False

    @classmethod
    def from_dict(cls, d: dict) -> "PracticeQuestion":
        ref = None
        if d.get("reference"):
            ref = PracticeReference.from_dict(d["reference"])
        return cls(
            id=d.get("id", ""),
            testId=d.get("testId", ""),
            examId=d.get("examId", ""),
            sectionId=d.get("sectionId", ""),
            sectionName=d.get("sectionName", ""),
            text=d.get("text", ""),
            options=list(d.get("options", [])),
            correctIndex=int(d.get("correctOptionIndex", d.get("correctIndex", 0)) or 0),
            explanation=d.get("explanation", ""),
            points=int(d.get("points", 1) or 1),
            topic=d.get("topic", ""),
            difficulty=d.get("difficulty", "MEDIUM"),
            orderIndex=int(d.get("orderIndex", 0) or 0),
            isActive=bool(d.get("isActive", True)),
            textHi=d.get("textHi", ""),
            optionsHi=list(d.get("optionsHi", [])),
            explanationHi=d.get("explanationHi", ""),
            reference=ref,
            imageUrl=d.get("imageUrl", ""),
            refChapter=d.get("refChapter", ""),
            refPage=d.get("refPage", ""),
            refQuestionId=d.get("refQuestionId", ""),
            isPYQ=bool(d.get("isPYQ", False)),
        )

    def to_dict(self) -> dict:
        d = asdict(self)
        d["correctOptionIndex"] = self.correctIndex
        del d["correctIndex"]
        if self.reference:
            d["reference"] = self.reference.to_dict()
        else:
            d["reference"] = None
        return d

    def validate(self) -> list[str]:
        errors: list[str] = []
        if not self.id.strip():
            errors.append("Question id is required.")
        if not self.testId.strip():
            errors.append("testId is required.")
        if not self.examId.strip():
            errors.append("examId is required.")
        if not self.sectionId.strip():
            errors.append("sectionId is required.")
        if not self.text.strip():
            errors.append("Question text is required.")
        if len(self.options) < 2:
            errors.append("At least 2 options are required.")
        if any(not o.strip() for o in self.options):
            errors.append("All options must be non-empty.")
        if len(set(o.strip().lower() for o in self.options)) != len(self.options):
            errors.append("Options must be unique (case-insensitive).")
        if not (0 <= self.correctIndex < len(self.options)):
            errors.append(
                "Correct index %d out of range for %d options."
                % (self.correctIndex, len(self.options))
            )
        try:
            pts = int(self.points)
            if pts < 1:
                errors.append("Points must be >= 1.")
        except (TypeError, ValueError):
            errors.append("Points must be a whole number.")
        if self.imageUrl and not (
            self.imageUrl.startswith("http://") or self.imageUrl.startswith("https://")
        ):
            errors.append("imageUrl must start with http:// or https://.")
        return errors

    def is_takeable(self) -> bool:
        return len(self.options) >= 2 and 0 <= self.correctIndex < len(self.options)


@dataclass
class PracticeSet:
    id: str = ""
    title: str = ""
    description: str = ""
    createdBy: str = ""
    createdByName: str = ""
    createdAtMs: int = 0
    questionIds: list[str] = field(default_factory=list)
    timeLimitMinutes: int = 0
    isActive: bool = True
    isPublic: bool = True
    totalQuestions: int = 0

    @classmethod
    def from_dict(cls, d: dict) -> "PracticeSet":
        return cls(
            id=d.get("id", ""),
            title=d.get("title", ""),
            description=d.get("description", ""),
            createdBy=d.get("createdBy", ""),
            createdByName=d.get("createdByName", ""),
            createdAtMs=int(d.get("createdAtMs", 0) or 0),
            questionIds=list(d.get("questionIds", [])),
            timeLimitMinutes=int(d.get("timeLimitMinutes", 0) or 0),
            isActive=bool(d.get("isActive", True)),
            isPublic=bool(d.get("isPublic", True)),
            totalQuestions=int(d.get("totalQuestions", 0) or 0),
        )

    def to_dict(self) -> dict:
        return asdict(self)


@dataclass
class UserProgress:
    uid: str = ""
    practiceSetId: str = ""
    questionId: str = ""
    selectedIndex: int = -1
    isCorrect: bool = False
    timeSpentSeconds: int = 0
    submittedAtMs: int = 0
    isSynced: bool = False

    @classmethod
    def from_dict(cls, d: dict) -> "UserProgress":
        return cls(
            uid=d.get("uid", ""),
            practiceSetId=d.get("practiceSetId", ""),
            questionId=d.get("questionId", ""),
            selectedIndex=int(d.get("selectedIndex", -1) or -1),
            isCorrect=bool(d.get("isCorrect", False)),
            timeSpentSeconds=int(d.get("timeSpentSeconds", 0) or 0),
            submittedAtMs=int(d.get("submittedAtMs", 0) or 0),
            isSynced=bool(d.get("isSynced", False)),
        )

    def to_dict(self) -> dict:
        return asdict(self)


@dataclass
class QuestionReport:
    id: str = ""
    questionId: str = ""
    reportedBy: str = ""
    reportedByName: str = ""
    reason: str = ""
    comment: str = ""
    status: str = "open"
    createdAtMs: int = 0
    resolvedAtMs: Optional[int] = None
    resolvedBy: Optional[str] = None

    @classmethod
    def from_dict(cls, d: dict) -> "QuestionReport":
        return cls(
            id=d.get("id", ""),
            questionId=d.get("questionId", ""),
            reportedBy=d.get("reportedBy", ""),
            reportedByName=d.get("reportedByName", ""),
            reason=d.get("reason", ""),
            comment=d.get("comment", ""),
            status=d.get("status", "open"),
            createdAtMs=int(d.get("createdAtMs", 0) or 0),
            resolvedAtMs=int(d["resolvedAtMs"]) if d.get("resolvedAtMs") is not None else None,
            resolvedBy=d.get("resolvedBy"),
        )

    def to_dict(self) -> dict:
        return asdict(self)


@dataclass
class LeaderboardEntry:
    uid: str = ""
    displayName: str = ""
    practiceSetId: str = ""
    totalScore: int = 0
    totalQuestions: int = 0
    accuracy: float = 0.0
    totalTimeSeconds: int = 0
    lastAttemptAtMs: int = 0

    @classmethod
    def from_dict(cls, d: dict) -> "LeaderboardEntry":
        return cls(
            uid=d.get("uid", ""),
            displayName=d.get("displayName", "") or d.get("alias", "") or f"Prayas-{d.get('uid', '')[:6]}",
            practiceSetId=d.get("practiceSetId", ""),
            totalScore=int(d.get("totalScore", d.get("bestScoreHundredths", 0)) or 0),
            totalQuestions=int(d.get("totalQuestions", d.get("maxScoreHundredths", 0)) or 0),
            accuracy=float(d.get("accuracy", d.get("accuracyPercent", 0.0)) or 0.0),
            totalTimeSeconds=int(d.get("totalTimeSeconds", 0) or 0),
            lastAttemptAtMs=int(d.get("lastAttemptAtMs", d.get("updatedAtMs", 0)) or 0),
        )

    def to_dict(self) -> dict:
        return asdict(self)


@dataclass
class AuthUser:
    uid: str = ""
    email: str = ""
    displayName: str = ""
    photoUrl: str = ""
    idToken: str = ""
    isAdmin: bool = False
