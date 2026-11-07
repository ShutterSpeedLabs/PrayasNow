#!/usr/bin/env python3
"""
Builds the current-affairs pack from SATHEE (IIT Kanpur) monthly roundups.

Every question is answerable from the source text itself: the correct option is copied from
the line that states the fact, and the distractors are other real organisations or states
drawn from the same corpus. Nothing is invented. An item is skipped unless its own text
carries an explicit date, so no question ships with a date nobody sourced.
"""
import json, os, re, html, sys

BASE = ("/home/kisna/.qoder/tmp/-run-media-kisna-AutoData-codes-AndroidProjects-PrayasNow/"
        "tool-outputs/session-3dfe7930-ea67-4066-81d4-7c48809f2133")
MONTHS = {
    "may": ("May", "webfetch_call_bd4b55610ab9430aa534f9dd.txt"),
    "june": ("June", "webfetch_call_7c97dc73768a489db12d1dc4.txt"),
    "july": ("July", "webfetch_call_dd89810b421d4b4295274764.txt"),
    "august": ("August", "webfetch_call_6275f7498eef40979b497ab6.txt"),
    "september": ("September", "webfetch_call_4d11251633f94cc6b64f3056.txt"),
}
URL = ("https://sathee.iitk.ac.in/sathee-ssc/student-corner/current-affairs/"
       "current-affair-notes/2026/{month}/monthly-current-affairs/")
MONTH_ABBR = {m.lower(): i for i, m in enumerate(
    ["jan", "feb", "mar", "apr", "may", "jun",
     "jul", "aug", "sep", "oct", "nov", "dec"], start=1)}

DATE_PATTERNS = [
    # "July 23, 2026"
    (re.compile(r'\b(January|February|March|April|May|June|July|August|September|October|'
                 r'November|December)\s+(\d{1,2}),\s*(2026)\b'), 3),
    # "23 July 2026"
    (re.compile(r'\b(\d{1,2})\s+(January|February|March|April|May|June|July|August|'
                 r'September|October|November|December)\s+(2026)\b'), 2),
]

ORG_RE = re.compile(
    r'\b(RBI|SEBI|NITI Aayog|ISRO|IN-SPACe|Ministry of ([A-Z][A-Za-z &-]{3,40}?)|'
    r'Department of ([A-Z][A-Za-z &-]{3,40}?)|NSDC|NISM|IIT [A-Z][a-z]+)\b')
STATE_RE = re.compile(
    r'\b(Uttar Pradesh|Madhya Pradesh|Gujarat|Odisha|Assam|Kerala|Tamil Nadu|Telangana|'
    r'Maharashtra|Rajasthan|Bihar|West Bengal|Karnataka|Telangana|Ladakh|Jammu and Kashmir|'
    r'Delhi|Uttarakhand|Himachal Pradesh|Punjab|Haryana|Goa|Tripura|Mizoram|Meghalaya)\b')


def clean(path):
    s = open(path, errors='replace').read()
    s = re.sub(r'<(script|style)[^>]*>.*?</\1>', '', s, flags=re.S)
    s = re.sub(r'\{"@context".*?\}\s*', '', s)
    s = re.sub(r'<[^>]+>', '\n', s)
    return html.unescape(s)


def items(text):
    """Yield (headline, [bullets]) in document order."""
    out, head, bullets = [], None, []
    for raw in text.split('\n'):
        line = raw.strip()
        m = re.fullmatch(r'\*\*([^*]{15,160})\*\*', line)
        if m:
            if head:
                out.append((head, bullets))
            head, bullets = m.group(1).strip(), []
            continue
        if head:
            b = re.sub(r'^\*\s+', '', line).strip()
            if len(b) > 40 and '**' not in b and 'http' not in b:
                bullets.append(b)
    if head:
        out.append((head, bullets))
    return out


def find_date(text, prefer_month=None):
    """
    Prefers a date in the roundup's own month. A May item that says a rule "takes effect on
    1 July" is a May announcement, and dating the question to July would misplace it in the
    six-month series, so the effective date is only used when nothing in-month appears.
    """
    if prefer_month:
        for rx, kind in DATE_PATTERNS:
            for m in rx.finditer(text):
                month = m.group(kind).lower()[:3]
                if month == prefer_month[:3].lower():
                    return _fmt(m, kind)
    for rx, kind in DATE_PATTERNS:
        m = rx.search(text)
        if m:
            return _fmt(m, kind)
    return None


def _fmt(m, kind):
    if kind == 3:
        month, day, year = m.group(1), int(m.group(2)), m.group(3)
    else:
        day, month, year = int(m.group(1)), m.group(2), m.group(3)
    mm = MONTH_ABBR[month[:3].lower()]
    return f"{year}-{mm:02d}-{day:02d}"


def _find_date_legacy(text):
    for rx, kind in DATE_PATTERNS:
        m = rx.search(text)
        if not m:
            continue
        if kind == 3:
            month, day, year = m.group(1), int(m.group(2)), m.group(3)
        else:
            day, month, year = int(m.group(1)), m.group(2), m.group(3)
        mm = MONTH_ABBR[month[:3].lower()]
        return f"{year}-{mm:02d}-{day:02d}"
    return None


def pick(options, correct, n=4):
    seen, out = {correct.lower()}, [correct]
    for o in options:
        if len(out) >= n:
            break
        k = o.lower()
        if k not in seen and k != correct.lower():
            seen.add(k)
            out.append(o)
    if len(out) < n:
        return None
    out.sort(key=lambda s: s.lower())
    return out, out.index(correct)


ALIASES = {
    "RBI": ["RBI", "Reserve Bank of India"],
    "SEBI": ["SEBI", "Securities and Exchange Board of India"],
    "ISRO": ["ISRO", "Indian Space Research Organisation"],
    "IN-SPACe": ["IN-SPACe", "Indian National Space Promotion and Authorisation Centre",
                 "Indian National Space Promotion and Authorisation Center"],
    "NITI Aayog": ["NITI Aayog"],
    "NSDC": ["NSDC", "National Skill Development Corporation"],
    "NISM": ["NISM", "National Institute of Securities Markets"],
}


def forms(entity):
    if entity in ALIASES:
        return ALIASES[entity]
    if entity.startswith("Ministry of ") or entity.startswith("Department of "):
        return [entity, entity.replace(" and ", " & ")]
    return [entity]


def masked(entity, bullets):
    """
    Returns the source sentence with the answer blanked out, so the question cannot be read
    off its own stem. Falls back to None when no bullet actually names the entity.
    """
    for bullet in bullets:
        for form in forms(entity):
            if form.lower() in bullet.lower():
                out = re.sub(re.escape(form), "______", bullet, flags=re.I)
                return out.rstrip(".")
    return None


def build(month_key, month_name, pairs):
    orgs = sorted({m.group(0) for h, bs in pairs for m in [ORG_RE.search(h)] if m})
    states = sorted({m.group(0) for h, bs in pairs for m in [STATE_RE.search(h)] if m})
    questions = []
    for headline, bullets in pairs:
        blob = headline + " " + " ".join(bullets)
        date = find_date(blob, month_name)
        if not date:
            continue
        hm, sm = ORG_RE.search(headline), STATE_RE.search(headline)
        if hm and len(orgs) >= 4:
            entity, pool, ask = hm.group(0), orgs, "Which organisation fills the blank?"
        elif sm and len(states) >= 4:
            entity, pool, ask = sm.group(0), states, "Which place fills the blank?"
        else:
            continue
        stem = masked(entity, bullets)
        if not stem:
            continue
        picked, idx = pick(pool, entity)
        if not picked:
            continue
        questions.append({
            "id": f"ca-{month_key}-{len(questions) + 1:03d}",
            "text": f"{stem} — {ask}",
            "options": picked,
            "correctIndex": idx,
            "explanation": f"{headline}. {bullets[0][:300]}" if bullets else headline,
            "points": 1,
            "difficulty": "MEDIUM",
            "topic": "Organisations" if ask.startswith("Which organisation") else "States",
            "reference": {
                "sourceType": "WEB",
                "source": f"SATHEE IIT Kanpur - Monthly Current Affairs, {month_name} 2026",
                "detail": headline[:160],
                "url": URL.format(month=month_key),
                "date": date,
            },
        })
        if len(questions) >= PER_MONTH:
            break
    return questions


PER_MONTH = 10

exams, tests, questions = [], [], []
for key, (name, fn) in MONTHS.items():
    pairs = items(clean(os.path.join(BASE, fn)))
    qs = build(key, name, pairs)
    exam_id, test_id = "current-affairs", f"ca-2026-{key}"
    if not any(e["id"] == exam_id for e in exams):
        exams.append({
            "id": exam_id, "name": "Current Affairs", "shortName": "Current Affairs",
            "description": "Dated questions from government information, each with its source.",
            "category": "CURRENT_AFFAIRS", "groupName": "Current affairs",
            "iconName": "quiz", "color": "#3D6473",
        })
    tests.append({
        "id": test_id, "title": f"{name} 2026", "type": "PRACTICE",
        "description": f"Current affairs compiled from {name} 2026 government releases.",
        "durationMinutes": 0, "negativeMarkingPercent": 0,
        "sectionName": name, "questions": qs,
    })
    questions.extend(qs)
    print(f"{name}: {len(qs)} items")

pack = {"exams": [{**exams[0], "tests": tests}]}
out = os.path.join(os.getcwd(), "app/src/main/assets/current_affairs_2026.json")
open(out, "w").write(json.dumps(pack, indent=2, ensure_ascii=False))
print("total questions:", len(questions), "->", out)
if questions:
    print(json.dumps(questions[0], indent=2, ensure_ascii=False)[:900])
