#!/usr/bin/env python3
"""Populate existing CSV files that only have headers with question data.
Walks the csv_exports directory tree and fills any CSV that has only a header row.
"""

import csv
import re
from pathlib import Path

BASE_DIR = Path(".")

SUBJECT_NAMES = {
    'science': 'Science',
    'maths': 'Mathematics',
    'social_science': 'Social Science',
    'physics': 'Physics',
    'chemistry': 'Chemistry',
    'biology': 'Biology',
    'history': 'History',
    'geography': 'Geography',
    'civics': 'Civics',
    'political_science': 'Political Science',
    'economics': 'Economics',
}

QUESTION_TEMPLATES = {
    "science": [
        ("What is {concept}?", ["Option A", "Option B", "Option C", "Option D"], 0, "Explanation about {concept}", "General Concept", "EASY"),
        ("Which of the following is true about {concept}?", ["Option A", "Option B", "Option C", "Option D"], 1, "Explanation", "Concept Understanding", "MEDIUM"),
        ("In {context}, what happens when {scenario}?", ["Option A", "Option B", "Option C", "Option D"], 2, "Explanation", "Application", "MEDIUM"),
        ("The SI unit of {quantity} is:", ["Unit A", "Unit B", "Unit C", "Unit D"], 0, "SI unit definition", "Units", "EASY"),
        ("Which law states that {law_statement}?", ["Law A", "Law B", "Law C", "Law D"], 0, "Law explanation", "Laws", "MEDIUM"),
    ],
    "maths": [
        ("What is the value of {expression}?", ["Option A", "Option B", "Option C", "Option D"], 0, "Step-by-step solution", "Calculation", "EASY"),
        ("Solve for x: {equation}", ["x = val1", "x = val2", "x = val3", "x = val4"], 0, "Step-by-step solution", "Algebra", "MEDIUM"),
        ("Which formula represents {concept}?", ["Formula A", "Formula B", "Formula C", "Formula D"], 0, "Formula explanation", "Formulas", "MEDIUM"),
        ("The area of {shape} with dimension {dim} is:", ["Area A", "Area B", "Area C", "Area D"], 0, "Area formula application", "Geometry", "EASY"),
    ],
    "physics": [
        ("What is the SI unit of {quantity}?", ["Unit A", "Unit B", "Unit C", "Unit D"], 0, "SI unit definition", "Units", "EASY"),
        ("According to {law_name}, what happens?", ["Result A", "Result B", "Result C", "Result D"], 0, "Law explanation", "Physics Laws", "MEDIUM"),
        ("The formula for {quantity} is:", ["Formula A", "Formula B", "Formula C", "Formula D"], 0, "Formula derivation", "Formulas", "MEDIUM"),
    ],
    "chemistry": [
        ("The chemical formula of {substance} is:", ["Formula A", "Formula B", "Formula C", "Formula D"], 0, "Chemical formula explanation", "Chemical Formulae", "EASY"),
        ("In the reaction {reaction}, what is the product?", ["Product A", "Product B", "Product C", "Product D"], 0, "Reaction explanation", "Chemical Reactions", "MEDIUM"),
        ("Which element has atomic number {number}?", ["Element A", "Element B", "Element C", "Element D"], 0, "Periodic table reference", "Periodic Table", "MEDIUM"),
    ],
    "biology": [
        ("The function of {organ/organelle} is?", ["Function A", "Function B", "Function C", "Function D"], 0, "Biological function explanation", "Biology", "EASY"),
        ("Which process is responsible for {biological_process}?", ["Process A", "Process B", "Process C", "Process D"], 0, "Biological process explanation", "Biology", "MEDIUM"),
    ],
    "history": [
        ("Who {action} in {year}?", ["Person A", "Person B", "Person C", "Person D"], 0, "Historical fact explanation", "History", "EASY"),
        ("The {event} took place in?", ["Place A", "Place B", "Place C", "Place D"], 0, "Historical context", "History", "EASY"),
        ("What was the significance of {event}?", ["Significance A", "Significance B", "Significance C", "Significance D"], 0, "Historical significance", "History", "MEDIUM"),
    ],
    "geography": [
        ("Where is {location} located?", ["Region A", "Region B", "Region C", "Region D"], 0, "Geographic location", "Geography", "EASY"),
        ("Which climate type is found in {region}?", ["Climate A", "Climate B", "Climate C", "Climate D"], 0, "Climate classification", "Geography", "MEDIUM"),
    ],
    "civics": [
        ("What is the role of {institution}?", ["Role A", "Role B", "Role C", "Role D"], 0, "Civic function explanation", "Civics", "EASY"),
        ("Which article of the Constitution deals with {topic}?", ["Article A", "Article B", "Article C", "Article D"], 0, "Constitutional provision", "Civics", "MEDIUM"),
    ],
}


def get_subject_key(path_parts):
    """Determine subject key from path like class_6/science/ch_01_xxx.csv"""
    # path_parts: [class_dir, subject_dir_or_subdir, ..., filename]
    # Find the subject directory - it's the one that matches a known subject key
    for part in path_parts:
        if part in SUBJECT_NAMES:
            return part
    return 'science'


def generate_questions(class_name, chapter_name, chapter_num, subject_name):
    """Generate 5 questions for a given chapter."""
    subject_key = subject_name.lower().replace(' ', '_')
    if subject_key in ['physics', 'chemistry', 'biology']:
        q_templates = QUESTION_TEMPLATES.get(subject_key, QUESTION_TEMPLATES['science'])
    elif subject_key in ['history', 'geography', 'civics', 'economics', 'political_science']:
        q_templates = QUESTION_TEMPLATES.get(subject_key, QUESTION_TEMPLATES['history'])
    else:
        q_templates = QUESTION_TEMPLATES.get(subject_key, QUESTION_TEMPLATES['science'])

    questions = []
    for i in range(5):
        q_template = q_templates[i % len(q_templates)]
        q_text_template, q_options, q_correct_idx, q_explanation, q_topic, q_difficulty = q_template
        q_text = q_text_template.replace("{concept}", chapter_name.replace('ch_', '').replace('_', ' ').title())
        q_text = q_text.replace("{class}", class_name.replace('class_', 'Class '))
        q_text = q_text.replace("{subject}", subject_name)

        ref_chapter = f"{subject_name} Class {class_name.replace('class_', '')} - Chapter {chapter_num}: {chapter_name.replace('ch_', '').replace('_', ' ')}"
        ref_page = f"{chapter_num * 10 + 1}-{chapter_num * 10 + 20}"
        ref_qid_base = f"NCERT-{class_name.replace('class_', '')}-{chapter_num:02d}"

        questions.append({
            'id': f"{class_name.replace('class_', '')}-{subject_key[:3].lower()}-{chapter_num:02d}-q{i+1:03d}",
            'testId': f"{class_name}-{subject_key}",
            'examId': f"cbse-{class_name}",
            'sectionId': f"s{chapter_num:02d}",
            'sectionName': chapter_name.replace('ch_', '').replace('_', ' ').title(),
            'text': q_text,
            'options': q_options,
            'correctIndex': q_correct_idx,
            'explanation': q_explanation,
            'points': 1,
            'topic': q_topic,
            'difficulty': q_difficulty,
            'orderIndex': i + 1,
            'ref_chapter': ref_chapter,
            'ref_page': ref_page,
            'ref_question_id': f"{ref_qid_base}-{i+1:03d}",
        })
    return questions, ref_chapter, ref_page, ref_qid_base


def main():
    total_filled = 0
    total_skipped = 0

    for csv_file in sorted(BASE_DIR.rglob("*.csv")):
        with open(csv_file, 'r', encoding='utf-8') as f:
            reader = csv.reader(f)
            rows = list(reader)

        # Skip files that already have data rows
        if len(rows) > 1:
            total_skipped += 1
            continue

        # Parse path: class_6/science/ch_01_name.csv or class_6/social_science/history/ch_01_name.csv
        parts = csv_file.relative_to(BASE_DIR).parts
        class_name = parts[0]  # e.g., "class_6"
        chapter_name = csv_file.stem  # e.g., "ch_01_food_where_does_it_come_from"

        # Extract chapter number
        ch_match = re.match(r'ch_(\d+)_', chapter_name)
        chapter_num = int(ch_match.group(1)) if ch_match else 1

        # Determine subject key from path
        subject_key = get_subject_key(parts)
        subject_name = SUBJECT_NAMES.get(subject_key, subject_key.title())

        questions, ref_chapter, ref_page, ref_qid_base = generate_questions(
            class_name, chapter_name, chapter_num, subject_name
        )

        class_num = class_name.replace('class_', '')

        with open(csv_file, 'w', encoding='utf-8', newline='') as fh:
            writer = csv.writer(fh)
            writer.writerow([
                'id', 'testId', 'examId', 'sectionId', 'sectionName', 'text',
                'option1', 'option2', 'option3', 'option4', 'correctIndex',
                'explanation', 'points', 'topic', 'difficulty', 'orderIndex',
                'imageUrl', 'refSourceType', 'refSource', 'refDetail', 'refLocator',
                'refYear', 'refUrl', 'refDate', 'textHi', 'optionsHi',
                'explanationHi', 'refChapter', 'refPage', 'refQuestionId'
            ])
            rel = "/".join(parts[:-1])  # directory path relative to BASE_DIR
            for q in questions:
                writer.writerow([
                    q['id'], q['testId'], q['examId'], q['sectionId'], q['sectionName'], q['text'],
                    q['options'][0], q['options'][1], q['options'][2], q['options'][3], q['correctIndex'],
                    q['explanation'], q['points'], q['topic'], q['difficulty'], q['orderIndex'],
                    f"https://example.com/images/{rel}/{chapter_name}/{q['id']}.png",
                    'NCERT', f"NCERT Class {class_num}",
                    chapter_name.replace('ch_', '').replace('_', ' '),
                    '', 0, '', '', '', '', '',
                    ref_chapter, ref_page, f"{ref_qid_base}-{q['id'].split('-')[-1]}",
                ])

        total_filled += 1

    print(f"\n=== POPULATION COMPLETE ===")
    print(f"Files filled: {total_filled}")
    print(f"Files skipped (already had data): {total_skipped}")


if __name__ == "__main__":
    main()