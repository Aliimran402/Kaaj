# Kaaj submission test report

**CSE471 · Group 08 · 19 December 2026 · Asia/Dhaka**

**Decision — ready for a local course demonstration.** The tested application passed the final automated
checks. The handoff still needs the correct revision, a rehearsal on the presentation machine and a check
of the course materials. See the [submission checklist](#submission-checklist).

## Tested revision

| Copy | Commit at verification | Included changes |
| --- | --- | --- |
| Local `conjob-intvoice` | `b1fb21eb05d35c49e75ec7184c004dc87adfa408` | All 12 original features, all three AI upgrades and both assistant fixes |
| `origin/conjob-intvoice` | `3bf922b` | Both assistants, before the fixes in `0fcd3e3` and `b1fb21e` |
| `origin/main` | `7f9bc36` | Includes the private offer checker. Conversational search and guided profiles are absent. |

Testing used clean Git exports of the 756 tracked files, before these documentation updates. A second export built
the jar independently. No changes to application code, assertions or migrations were needed. Both exports used
temporary configuration. Database tests used Testcontainers or a dedicated Compose project with disposable
PostgreSQL databases. All users, credentials for test accounts, documents, speech and job offers were fictional.
Mail stayed in the test environment.

## Automated results

| Check | Final outcome | Evidence |
| --- | --- | --- |
| Backend | 358 passed | Maven discovered 365 tests in 69 classes. Zero failures or errors. The seven live methods were skipped in this run and tested separately. |
| Database | Passed | PostgreSQL 18.7 applied all 18 Flyway migrations through V380 on fresh databases. The populated upgrade rehearsal belongs to the [14 December run](PROJECT_CONTEXT.md#full-run-on-14-december). |
| Frontend | 304 passed across 57 files | Full Vitest rerun with two workers and the project's default per-test timeout. See [reruns](#reruns-and-warnings). |
| Launcher and generator | 18 passed | Node tests for setup, repairs and job generation. A separate integration check published 20 distinct bilingual jobs. |
| Web build | Passed | Clean `npm ci`, dependency validation, lint, TypeScript and Vite. `npm audit` reported zero known vulnerabilities at the time of the check. |
| Packaged app | Passed | Standard `-Pweb` build produced a 108,301,966-byte jar containing the frontend. Edge loaded its UI and API. |
| [Browser suite](web/e2e/README.md) | 13/13 default scenarios passed | Sign-up and login, mobile and conversational search, the guided profile, discovery, applications, ranking, certificates, chat, moderation and local OCR. |
| Opt-in browser tests | Passed in all three modes | The same benchmark test ran on two 100-offer sets. A second test replayed all 200 transcripts. Each mode skipped only the test for the other mode. |
| Live provider | 7/7 passed, zero skipped | Six evaluation classes with fictional inputs, including two voice methods. [Scores below](#live-gemini-results). |

### Performance

On 1,000 published jobs, local database search took **42 ms at p95** across 100 queries (55 ms maximum).
Personalized feed ranking took **193 ms at p95** across 40 rankings (226 ms maximum).
Both met the 500 ms project target. These measurements exclude browser rendering, live model latency
and production traffic.

### Reruns and warnings

- The first frontend run passed 303/304. `JobDetailPage.test.tsx` did not find the **Closing date** heading
  during initial rendering while other suites were running. All 304 passed on the next full run. Edge also saved,
  changed, reloaded and removed the deadline on a published job. A timing issue under load remains possible.
- The extra generator check first returned HTTP 405 under the default Spring profile.
  [DemoJobController](src/main/java/app/kaaj/job/internal/DemoJobController.java) is enabled only with `dev`.
  The check passed under the profile used by [the launcher](scripts/jobs/services.mjs). Use that profile when
  preparing example jobs. The closing-date and review checks passed under both profiles.
- Maven reported HTTP 401 while looking up optional repository metadata. npm reported a Tesseract.js
  postinstall-script warning. The normal package build and both screenshot datasets completed without a workaround.
  The host had a Maven cache. A fully offline first installation was outside this run.

## Three AI upgrades

### Md. Imran Ali — conversational job search

A supplementary test sent **170 messages across 100 scenarios** through the packaged interpretation API
with Gemini off, applied each response with the actual web filter editor and checked the URL round trip.
All 100 matched every expected filter after every turn. Ten templates across ten areas yielded 30 single-turn
and 70 two-turn cases in English, Bangla and Banglish. Cases covered schedules versus pay, daily and monthly
wages, exclusions, corrections, clearing specific filters, area changes and reset.

Edge additionally checked a Banglish search with a map pin, a 5 km to 3 km refinement, a live Gemini query
and a shift exclusion. The scripted set meets the numerical 90/100 target for these templates.
Independent requests from workers would provide a stronger measure of generalization.

### Shafin Ahmed — guided voice profile

Edge exercised denied microphone access and typed Bangla answers. In a separate live run, synthetic English
speech went through the browser recorder as a 16 kHz mono WAV without a transcript. Gemini extracted the
name, occupation and five years of experience. A typed correction changed five years to six and set Mirpur.
The profile stayed unchanged until confirmation. In an existing profile, saving only selected updates preserved
the old phone, wage, home and occupation. The short-answer tests distinguish missing experience from an
explicit zero. A physical microphone, spoken Bangla and the proposed 50 varied recordings remain unverified.

### Ahsan Habib — private offer analysis

Each set has 50 fictional scams and 50 ordinary offers, equally split between pasted text and generated images.
The first decision counts, before any corrections. Medium and high risk count as flags. An unclear answer stays
in its original group and earns no detection.

| Known set, Gemini off | Scams flagged | Ordinary offers flagged | Unclear | Correct closest example | Images with transcript differences |
| --- | ---: | ---: | ---: | ---: | ---: |
| [Development](web/e2e/offer-benchmark.tsv) | 49/50 | 0/50 | 1 | 20/20 | 4/50 |
| [Validation rerun](web/e2e/offer-validation.tsv) | 49/50 | 0/50 | 3 | 20/20 | 8/50 |

Both sets met the targets of at least 45 detections, at most five false alarms and at least 16 correct
retrievals. All quoted warnings matched the input. Of four unclear decisions, two involved scams and two
involved ordinary offers. Replaying the 200 transcripts produced zero changed risk decisions.
The rules had already been adjusted using these examples. For performance on previously unseen messages,
cite the [original frozen validation](AI_UPGRADE_PLAN.md#evaluation-results-on-18-december-2026) of 47/50
scams flagged and 0/50 ordinary offers flagged. Avoid claiming 98% real-world accuracy.

## Live Gemini results

The dedicated run used `gemini-3.5-flash-lite` and `gemini-embedding-2`. Model responses can vary.
The offer and screening tasks evaluate different inputs and decisions.

| Evaluation | Result |
| --- | --- |
| Credential reading | All 30 certificates matched on type, number, holder, expiry and course. The set contains 15 private vocational and 15 training examples. |
| Job matching | The expected job ranked first by combined score and in the top three by embedding similarity for 8/8 profiles against 12 jobs. |
| Voice profile | 10/10 transcripts read, 63/63 facts matched. Three short guided answers passed in a second test. |
| Job drafting | 15/15 model answers, 93/93 facts matched and zero invented wages. |
| Outside offers | 12/12 model answers and expected outcomes, with one additional warning beyond the rules. |
| Job post screening | 24/24 model answers. The combined checker referred 12/12 scams, including all seven missed by rules alone, and held 0/12 ordinary posts. |

## Additional checks and limits

A separate Edge scenario hired a worker, published a four-star review and checked it in a signed-out 360 px
window. It showed the review and verification status without the worker's name, email or phone. Editing and
deleting the review updated the public page. This scenario, the deadline and generator checks, the 100-search
test and the live assistant exercises are supplemental checks outside the standard suite counts.

A scan of tracked files found no private environment file, common credential patterns or unresolved merge
markers. This was a limited hygiene check. Real Gmail delivery, Google OAuth callbacks, other operating
systems, production security and large-scale load were outside this run. The standard tests cover the
application's Google sign-in behavior with simulated provider responses.

## Reproduce the repository tests

Use Java 25, Node.js 24, npm, Docker Compose and Edge on Windows. Configure a private root `.env`
using [manual setup](README.md#manual-startup). Keep real user data out of the tests.
The regular Maven suite ran offline using cached dependencies. The commands below allow downloads for a first run.

```powershell
node --test scripts/jobs/generate.test.mjs scripts/jobs/startup.test.mjs
.\mvnw.cmd test "-Dai-eval=false" "-Dspring.ai.google.genai.api-key="
.\mvnw.cmd -Pweb -DskipTests package
docker compose up -d db
Push-Location web
npm.cmd ci
node check-dependencies.mjs
npm.cmd run lint
npm.cmd run build
npm.cmd test -- --maxWorkers=2
npm.cmd audit
$env:KAAJ_E2E_BROWSER = 'msedge'
$env:KAAJ_E2E_DATABASE = 'kaaj_e2e_submission19'
$env:KAAJ_E2E_PORT = '8119'
$env:KAAJ_OFFER_BENCHMARK = 'true'
npm.cmd run e2e -- --trace off
$env:KAAJ_OFFER_BENCHMARK = 'validation'
npm.cmd run e2e -- offer-benchmark.e2e.ts --trace off
$env:KAAJ_OFFER_BENCHMARK = 'replay'
npm.cmd run e2e -- offer-benchmark.e2e.ts --trace off
Remove-Item Env:\KAAJ_OFFER_BENCHMARK
Pop-Location
```

Playwright **drops and recreates the named test database** on each run. Use a disposable database.
The first invocation runs the 13 regular scenarios plus the development benchmark. Without the benchmark
variable, only the 13 regular scenarios run. See [browser setup](web/e2e/README.md) for Chromium.

For the live run, set `GEMINI_API_KEY` privately and start Docker. The following command uses provider quota
and sends the repository's fictional samples. Check the skipped count and actual answer counts.

```powershell
.\mvnw.cmd test "-Dtest=*EvalTests" "-Dai-eval=true"
```

## Submission checklist

- [ ] Open the exact source archive or Git reference an examiner will receive. Confirm that it contains
  the assistant fixes and this report. A link to the remote `main` observed during testing would omit both assistants.
- [ ] Run the [15-minute rehearsal](DEMO.md) on the presentation laptop with a real microphone, a spoken
  Bangla correction, fictional certificate, separate accounts, chat and moderation. Keep the typing fallback ready.
- [ ] Confirm the report and slides against the course rubric. The tracked files included a demo script
  and sample certificate. The final slides, course report and grading rubric were unavailable for inspection.
  Use the [requirements](requirement.md) and [AI evaluation limits](AI_UPGRADE_PLAN.md) for the presentation.
