# Publishing the previous-year papers

The SSC previous-year question corpus is **not** in the repo. It is a large third-party
dataset that is built into packs on demand and published by whoever holds a service-account
key. This file records exactly how, so the process is reproducible.

## What is here

| Thing | Purpose |
| --- | --- |
| `tools/build_pyq_pack.js` | Converts the source corpus into PrayasNow content packs |
| `tools/load_pack_emulator.js` | Loads a pack into the running Firestore emulator (Admin SDK) |
| `scripts/seed_content.js` | Publishes a pack to a real project (needs a service-account key) |

## Source corpus

The papers come from the public SSC previous-year-question corpus
(`pritammaity7/repeatermock-pyq-papers`), which collects official SSC question papers as
structured JSON: options, the correct answer, a written solution, and a concept tag.

**Licence note.** That repository carries no licence file. The underlying exam papers are
public documents; the app is free and ad-free. This was a deliberate decision, recorded here
rather than buried: if the project ever becomes commercial, revisit it before publishing more.

## Build the packs

Clone the corpus somewhere outside the repo (it is ~400 MB):

```bash
git clone --depth 1 --filter=blob:none --sparse \
  https://github.com/pritammaity7/repeatermock-pyq-papers.git /tmp/opencode/pyq-papers
cd /tmp/opencode/pyq-papers
git sparse-checkout set SSC-CGL SSC-CHSL SSC-MTS SSC-GD SSC-CPO SSC-Selection-Post SSC-Stenographer
```

Then build:

```bash
cd /path/to/PrayasNow
node tools/build_pyq_pack.js \
  --source /tmp/opencode/pyq-papers \
  --out /tmp/opencode/pyq_final.json \
  --split /tmp/opencode/publish
```

Flags:

| Flag | Effect |
| --- | --- |
| `--split DIR` | One pack file per exam, which is how you want to publish (resumable per exam) |
| `--min-year 2019` | Drop older papers. Default 2019. Pass `--min-year 0` to keep everything |
| `--exam SSC-CGL` | Only one exam |
| `--years 2021,2023,2024` | One paper per listed year — useful for a small sample |
| `--papers N` | Only the first N papers per exam |

Current output: **7 exams, 1,382 papers, 148,050 questions** (2019–2026), ~281 MB total.

## Publish to a real project

```bash
# npm install firebase-admin   (run once, in a directory with node_modules)
export GOOGLE_APPLICATION_CREDENTIALS=/path/to/serviceAccountKey.json
node scripts/seed_content.js /path/to/serviceAccountKey.json \
  --pack /tmp/opencode/publish/ssc-cgl.json
```

Repeat for each file. `seed_content.js` batches writes and is idempotent — re-running
updates the same documents by id rather than duplicating them, so an interrupted import can
be resumed by running the same file again.

**Cost:** writes are the only real charge. 148k questions + 1,382 tests + 7 exams ≈
176k document writes, roughly **$0.32** at standard pricing, plus about **$0.05/month** for
storage. Reads dominate after that, and only when students open tests.

## Verify on a device first

Point the app at the emulator, then:

```bash
./node_modules/.bin/firebase emulators:start --only auth,firestore --project <project-id>
# in another shell:
node tools/load_pack_emulator.js /tmp/opencode/publish/ssc-stenographer.json --project <project-id>
adb -s <device> reverse tcp:9099 tcp:9099
adb -s <device> reverse tcp:8080 tcp:8080
adb shell pm clear me.shutterspeedlabs.prayasnow   # resets the catalogue sync gate
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=me.shutterspeedlabs.prayasnow.PyqBrowseFlowTest
```

`PyqBrowseFlowTest` asserts the PYQ papers are grouped by year. Note the sync gate: the
app re-reads the catalogue at most once every six hours per install
(`CatalogueSyncRepository`), so clearing app data is required after seeding content.

## Regenerating after the source changes

The converter is deterministic for a fixed checkout, so a rebuilt pack with the same input
produces the same ids and updating in place is safe. The validation gate is
`PyqPackValidationTest`, which runs the app's own `parseContentPack()` over a sample pack —
run `:app:testDebugUnitTest` before publishing, because that test catches a malformed pack
(a duplicate option, a missing field) that would otherwise only show up on a device.