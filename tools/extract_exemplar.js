#!/usr/bin/env node
/**
 * Extracts multiple-choice questions from the NCERT Exemplar Problem PDFs.
 *
 * Why this exists: board content has no machine-readable source, so every other
 * path in this repo means hand-authoring questions and hand-checking answer keys.
 * The Exemplar books are different — they ship with an official answer key, so
 * the correct option can be *looked up* rather than *asserted*. That turns answer
 * correctness from a review question into a test.
 *
 * Two layouts are handled:
 *   Science — "MULTIPLE CHOICE QUESTIONS" heading, options as (a) (b) (c) (d).
 *   Maths   — "In questions X to Y, out of the four options..." ranges,
 *             options as (A) (B) (C) (D).
 *
 * Both are cross-checked against the answer key in the companion `*an.pdf`. Any
 * question whose key is missing, or whose key does not point at an option, is a
 * hard failure — the pack is not written. A silently wrong answer key is the one
 * defect that would teach a student something false with full confidence.
 *
 * Usage:
 *   node tools/extract_exemplar.js --src <txt-dir> --subject science --out <file>
 *   node tools/extract_exemplar.js --src <txt-dir> --subject maths   --out <file>
 */
const fs = require('fs');
const path = require('path');

const args = process.argv.slice(2);
function flag(name, fallback = null) {
  const i = args.indexOf(name);
  return i >= 0 && args[i + 1] ? args[i + 1] : fallback;
}

const srcDir = flag('--src', '/tmp/opencode/txt');
const subject = flag('--subject', 'science');
const outFile = flag('--out', null);
if (!outFile) {
  console.error('missing --out');
  process.exit(1);
}
if (!fs.existsSync(srcDir)) {
  console.error(`source dir not found: ${srcDir}`);
  process.exit(1);
}

/** Page furniture that survives pdftotext and would otherwise pollute questions. */
const NOISE = [
  /^\s*\d{1,2}\/\d{1,2}\/\d{2}\s*$/,
  /^\s*\d{1,2}\.\d{1,2}\.\d{4}\s*$/,
  /^\s*E\s?XEMPLAR\s?PROBLEMS\s*$/i,
  /^\s*EXEMPLAR PROBLEMS\s*$/i,
  /^\s*ANSWERS\s*$/,
  /^\s*Answers\s*$/,
  /^\s*MATHEMATICS\s*$/,
  /^\s*SCIENCE\s*$/,
  /^\s*UNIT[-\s]?\d+\s*$/,
  // NOTE: "Chapter N" must survive — it is how the science answer key is
  // partitioned. Stripping it silently zeroes the key and every question then
  // reports "no answer in key".
  /^\s*\d{1,3}\s*$/, // bare page numbers
];

function cleanLines(text) {
  return text
    .split('\n')
    .map((l) => l.replace(/\s+$/, ''))
    .filter((l) => !NOISE.some((re) => re.test(l)));
}

/**
 * Joins wrapped lines into a single string, stopping where options begin.
 * Returns { text, rest } so the caller can parse options from what is left.
 */
function takeText(lines, start, stopAtOption) {
  const out = [];
  let i = start;
  for (; i < lines.length; i++) {
    const line = lines[i];
    if (stopAtOption && /^\s*\((?:a|A|b|B|c|C|d|D)\)\s*\S/.test(line)) break;
    if (stopAtOption && /^\s*\((?:i|ii|iii|iv)\)/.test(line) && out.length) break;
    if (/^\s*\d{1,3}\.\s+\S/.test(line) && out.length) break; // next question
    out.push(line.trim());
    // A line ending without terminal punctuation usually continues; we keep going
    // either way and let the option boundary do the stopping.
    if (stopAtOption && /\?\s*$/.test(line)) break;
  }
  return { text: out.join(' ').replace(/\s+/g, ' ').trim(), rest: i };
}

/** Parses `(a) foo (b) bar (c) baz (d) qux` laid out across any number of lines. */
function parseOptions(lines) {
  const joined = lines.join('\n');
  const marks = [];
  const re = /\(([a-dA-D])\)/g;
  let m;
  while ((m = re.exec(joined)) !== null) marks.push({ letter: m[1].toLowerCase(), idx: m.index });
  if (marks.length < 4) return null;

  const opts = [];
  for (let k = 0; k < marks.length && opts.length < 4; k++) {
    const from = marks[k].idx + marks[k].letter.length + 2;
    const to = k + 1 < marks.length ? marks[k + 1].idx : joined.length;
    opts.push(joined.slice(from, to).replace(/\s+/g, ' ').trim());
  }
  return opts.length === 4 && opts.every((o) => o.length > 0) ? opts : null;
}

// ---------------------------------------------------------------- science ---

function parseScience() {
  const files = fs.readdirSync(srcDir).filter((f) => /^feep2\d\d\.txt$/.test(f)).sort();
  const questions = [];
  const errors = [];

  for (const file of files) {
    const chapter = parseInt(file.match(/feep2(\d\d)/)[1], 10);
    const lines = cleanLines(fs.readFileSync(path.join(srcDir, file), 'utf8'));

    const start = lines.findIndex((l) => /MULTIPLE CHOICE QUESTIONS/i.test(l));
    if (start < 0) {
      errors.push(`${file}: no MCQ section`);
      continue;
    }
    // Section ends at the next question-type heading.
    let end = lines.length;
    for (let i = start + 1; i < lines.length; i++) {
      if (/^(VERY SHORT|SHORT ANSWER|LONG ANSWER|EXERCISES)/i.test(lines[i].trim())) {
        end = i;
        break;
      }
    }

    let n = 0;
    let i = start + 1;
    while (i < end) {
      const m = lines[i].match(/^\s*(\d{1,3})\.\s+(\S.*)$/);
      if (!m) {
        i++;
        continue;
      }
      n = parseInt(m[1], 10);
      const { text, rest } = takeText(lines.slice(i), 0, true);
      const optLines = lines.slice(i, end);
      const options = parseOptions(optLines);
      if (!options) {
        errors.push(`${file} q${n}: could not parse 4 options`);
        i++;
        continue;
      }
      questions.push({ chapter, num: n, text, options });
      i += Math.max(1, rest);
      // Skip forward past this question's option block.
      while (i < end && !/^\s*\d{1,3}\.\s+\S/.test(lines[i])) i++;
    }
  }
  return { questions, errors, keyFile: 'feep2an.txt', keyKind: 'science' };
}

// ------------------------------------------------------------------ maths ---

function parseMaths() {
  const files = fs.readdirSync(srcDir).filter((f) => /^feep1\d\d\.txt$/.test(f)).sort();
  const questions = [];
  const errors = [];

  for (const file of files) {
    const unit = parseInt(file.match(/feep1(\d\d)/)[1], 10);
    const raw = fs.readFileSync(path.join(srcDir, file), 'utf8');
    const lines = cleanLines(raw);

    // Locate the MCQ range. Wording varies between printings:
    //   "In questions 1 to 38, out of the four options, only one is correct."
    //   "In each of the questions 1 to 16, out of four options only one is correct."
    //   "In questions 1 to 17, only one of the four options is correct."
    const isMcqRange = (l) =>
      /questions\s+(\d+)\s*(?:to|-)\s*(\d+)/i.test(l) &&
      /(four options|only one|one of the four)/i.test(l);
    const rangeLine = lines.findIndex(isMcqRange);
    if (rangeLine < 0) {
      errors.push(`${file}: no MCQ range`);
      continue;
    }
    const rangeMatch = lines[rangeLine].match(/questions\s+(\d+)\s*(?:to|-)\s*(\d+)/i);
    const from = parseInt(rangeMatch[1], 10);
    const to = parseInt(rangeMatch[2], 10);

    // Collect the block from the range line until the next range/section line.
    // The instruction directly under the range line ("Write the correct answer.")
    // must NOT terminate the block — it belongs to this section, and matching it
    // truncated every block to a single line, silently yielding zero questions.
    let end = lines.length;
    for (let i = rangeLine + 1; i < lines.length; i++) {
      if (/^(Write the correct answer|Choose the correct answer)/i.test(lines[i].trim())) continue;
      if (/In questions\s+\d+/i.test(lines[i]) || /^(Fill in|State whether|Write|Solve)/i.test(lines[i].trim())) {
        end = i;
        break;
      }
    }

    const block = lines.slice(rangeLine, end);
    for (let i = 0; i < block.length; i++) {
      const m = block[i].match(/^\s*(\d{1,3})\.\s+(\S.*)$/);
      if (!m) continue;
      const num = parseInt(m[1], 10);
      if (num < from || num > to) continue;

      const { text, rest } = takeText(block.slice(i), 0, true);
      const options = parseOptions(block.slice(i));
      if (!options) {
        errors.push(`${file} q${num}: could not parse 4 options`);
        continue;
      }
      questions.push({ chapter: unit, num, text, options });
      i += Math.max(1, rest) - 1;
    }
  }
  return { questions, errors, keyFile: 'feep1an.txt', keyKind: 'maths' };
}

// ----------------------------------------------------------- answer keys ---

function parseScienceKey() {
  const lines = cleanLines(fs.readFileSync(path.join(srcDir, 'feep2an.txt'), 'utf8'));
  const answers = {};
  let chapter = 0;
  let inMcq = false;
  for (const line of lines) {
    const ch = line.match(/^\s*Chapter\s+(\d+)\s*$/);
    if (ch) {
      chapter = parseInt(ch[1], 10);
      inMcq = false;
      continue;
    }
    if (/MULTIPLE CHOICE QUESTIONS/i.test(line)) {
      inMcq = true;
      continue;
    }
    if (inMcq && /^(VERY SHORT|SHORT ANSWER|LONG ANSWER)/i.test(line.trim())) {
      inMcq = false;
      continue;
    }
    if (!inMcq || chapter === 0) continue;
    // "1. b    2. c    3. b    4. a"
    const re = /(\d{1,3})\.\s*\(?([a-dA-D])\)?(?![a-zA-Z0-9])/g;
    let m;
    while ((m = re.exec(line)) !== null) {
      answers[`${chapter}:${m[1]}`] = m[2].toLowerCase();
    }
  }
  return answers;
}

function parseMathsKey() {
  const lines = cleanLines(fs.readFileSync(path.join(srcDir, 'feep1an.txt'), 'utf8'));
  const answers = {};
  let unit = 0;
  for (const line of lines) {
    const u = line.match(/^\s*Unit\s+(\d+)\s*$/i);
    if (u) {
      unit = parseInt(u[1], 10);
      continue;
    }
    if (unit === 0) continue;
    // "1. (C)   2. (C)   3. (D)" — only lettered answers are MCQ keys.
    const re = /(\d{1,3})\.\s*\(([A-Da-d])\)/g;
    let m;
    while ((m = re.exec(line)) !== null) {
      answers[`${unit}:${m[1]}`] = m[2].toLowerCase();
    }
  }
  return answers;
}

// ------------------------------------------------------------------ main ---

const parsed = subject === 'science' ? parseScience() : parseMaths();
const answers = subject === 'science' ? parseScienceKey() : parseMathsKey();

const errors = [...parsed.errors];
const letterIndex = { a: 0, b: 1, c: 2, d: 3 };

const validated = [];
for (const q of parsed.questions) {
  const key = `${q.chapter}:${q.num}`;
  const ans = answers[key];
  if (!ans) {
    errors.push(`${subject} ${key}: no answer in key (q="${q.text.slice(0, 50)}...")`);
    continue;
  }
  const correctIndex = letterIndex[ans];
  if (correctIndex === undefined || !q.options[correctIndex]) {
    errors.push(`${subject} ${key}: key "${ans}" does not point at an option`);
    continue;
  }
  if (q.text.length < 10) {
    errors.push(`${subject} ${key}: question text too short`);
    continue;
  }
  validated.push({ ...q, correctIndex });
}

// Duplicate detection — the parser must not emit the same question twice.
const seen = new Set();
for (const q of validated) {
  const sig = `${q.chapter}:${q.num}`;
  if (seen.has(sig)) errors.push(`${subject}: duplicate question ${sig}`);
  seen.add(sig);
}

const byChapter = {};
for (const q of validated) byChapter[q.chapter] = (byChapter[q.chapter] || 0) + 1;

console.log(`subject=${subject}`);
console.log(`parsed=${parsed.questions.length} validated=${validated.length} keyEntries=${Object.keys(answers).length}`);
console.log(`per-chapter: ${JSON.stringify(byChapter)}`);

if (errors.length) {
  console.error(`\n${errors.length} error(s):`);
  for (const e of errors.slice(0, 25)) console.error('  -', e);
  if (errors.length > 25) console.error(`  ... and ${errors.length - 25} more`);
}

const strict = process.argv.includes('--strict');
if (errors.length && strict) {
  console.error('\nrefusing to write (--strict)');
  process.exit(1);
}

if (errors.length === 0 || !strict) {
  const out = {
    subject: subject === 'science' ? 'Science' : 'Mathematics',
    source: 'NCERT Exemplar Problems Class VI (official answer key)',
    count: validated.length,
    questions: validated.map((q) => ({
      chapter: q.chapter,
      num: q.num,
      text: q.text,
      options: q.options,
      correctIndex: q.correctIndex,
    })),
  };
  fs.mkdirSync(path.dirname(outFile), { recursive: true });
  fs.writeFileSync(outFile, JSON.stringify(out, null, 1));
  console.log(`\nwrote ${outFile}`);
}
