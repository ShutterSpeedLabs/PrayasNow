# Publishing the previous-year papers

The SSC previous-year question corpus is **not** in the repo. It is a large third-party
dataset that is built into packs on demand and published by whoever holds a service-account
key. This file records exactly how, so the process is reproducible.

## What is here

| Thing | Purpose |
| --- | --- |
| `tools/build_pyq_pack.js` | Converts the source corpus into PrayasNow content packs |
| `tools/load_pack_emulator.js` | Loads a pack into the running Firestore emulator (Admin SDK) |
| `scripts/seed_content.js` | Publishes a pack to a real project, using the Firebase CLI login or a service-account key |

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

No service-account key is needed if the machine is already logged in to the Firebase CLI:

```bash
./node_modules/.bin/firebase login:list          # confirm who you are
node scripts/seed_content.js --pack content_packs/ssc-stenographer.json
```

The script mints an OAuth token from the CLI's stored refresh token and writes through the
Firestore REST API. The Node client refuses refresh-token credentials, which is why this used
to require a downloaded key.

To publish a specific project: `--project <id>` (default comes from `.firebaserc`).

With a service-account key instead (CI, or a machine with no CLI login):

```bash
export GOOGLE_APPLICATION_CREDENTIALS=/path/to/serviceAccountKey.json
node scripts/seed_content.js /path/to/serviceAccountKey.json --pack content_packs/ssc-cgl.json
```

Flags:

| Flag | Effect |
| --- | --- |
| `--pack FILE` | Publish one pack (repeatable). Default: the bundled starter packs |
| `--resume` | Skip the writes a previous run already committed, using a local progress file |
| `--progress FILE` | Where that progress is kept. Default `logs/progress.json` |
| `--dry-run` | Report how many documents would be written, and how many are left |
| `--project ID` | Project to write to |

Without `--resume`, re-running a pack rewrites every document by id (idempotent, no
duplicates). With it, re-running writes only what is missing.

`--resume` remembers how many documents it committed, rather than asking Firestore which
ones exist. That is deliberate: on Spark the read quota (50,000/day) is smaller than the
write quota, so scanning a 32k-question pack to find gaps would spend most of the day's
reads on bookkeeping. The count is stored with a fingerprint of the document ids, so a
rebuilt pack is never resumed against a stale offset.

### The daily write quota is the real limit on Spark

The project is on the free Spark plan, where Firestore allows **20,000 writes and 50,000
reads per day** — shared with the app's own traffic. The full corpus is 149,439 writes, so
it needs about eight days, and each of those days spends the whole budget.

`scripts/publish_daily.sh` runs the packs once a day, starting just after the quota resets
at midnight Pacific, and stops on its own when everything is published:

```bash
nohup bash scripts/publish_daily.sh > logs/publish_daily.log 2>&1 &
```

It is safe to interrupt: each pass resumes, so a missed day costs time and nothing else.
On a machine that sleeps overnight, run it by hand after the reset instead.

On the Blaze plan the same import is a single ~17-minute run for roughly **$0.30**, and the
quota stops being a constraint. That is the faster option if you are willing to upgrade.

**Cost on Blaze:** 149,439 writes ≈ $0.27, plus ~180 MB of storage at about $0.05/month.
Reads dominate after that, and only when students open tests.

## Verify on a device first

Point the app at the emulator, then:

```bash
./node_modules/.bin/firebase emulators:start --only auth,firestore --project <project-id>
# in another shell:
node tools/load_pack_emulator.js /tmp/opencode/publish/ssc-stenographer.json --project <project-id>
adb -s <device> reverse tcp:9099 tcp:9099
adb -s <device> reverse tcp:8080 tcp:8080
adb shell pm clear app.shutterspeedlabs.prayasnow   # resets the catalogue sync gate
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.shutterspeedlabs.prayasnow.PyqBrowseFlowTest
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