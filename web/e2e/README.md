# End-to-end tests (Playwright)

**19 December 2026 · `b1fb21e`** — All 13 default scenarios passed in Edge against the packaged app.
Playwright lists 15 tests in six files. The other two are the [offer benchmark and replay](#job-offer-evaluation).
Run the benchmark in each dataset mode, then run the replay. See the [verification benchmarks](../../DOCUMENTATION.md#7-verification--benchmarks)
for the dataset scores and supplemental checks.

Run `npm.cmd run e2e -- --list` in `web/` to list the tests without starting the app.
After setup, use `npm.cmd run e2e -- assistants.e2e.ts` for the three assistant scenarios.

| Browser scenario | What the test checks |
| --- | --- |
| Account access | Sign up with the email code, sign out and sign back in |
| Incorrect password | Reject a failed login |
| Mobile search | Start in Bangla, switch to English, pin a place with touch and keyboard, and apply a radius |
| [Search exclusions and pay](assistants.e2e.ts) | Keep the monthly minimum when the worker mentions days per week and exclude rejected shifts and job types |
| [Conversational search](assistants.e2e.ts) | Apply several filters in Banglish, pin an origin, reduce 5 km to 3 km and check the Bangla mobile layout |
| [Guided voice profile](assistants.e2e.ts) | Simulate failed playback and microphone denial, type Bangla replies, correct experience, confirm pay and leave without saving |
| Employer sign-up | Open registration from the hiring link and keep the role and language after a reload |
| Job discovery | Show a matching post in “Jobs for you” and apply with one click |
| Applicant ranking | Compare best fit with application order |
| Private certificate | Upload a training certificate, approve it as an admin and show the badge on the profile |
| Chat and moderation | Navigate status tabs by keyboard, shortlist, mask contact details, report a fee request and verify removal for both participants |
| [Offer screenshot and clarification](offer-check.e2e.ts) | Mask part of an image locally, correct the transcript, then compare worker payment with employer coverage |
| [Bangla offer screenshot](offer-check.e2e.ts) | Read Bangla locally, edit the transcript, check the displayed kit cost and verify that the page fits a 360 px screen |

Playwright runs with Gemini disabled. The [live Gemini evaluations](../../DOCUMENTATION.md#running-tests)
run separately through Maven. The [demo rehearsal](../../DOCUMENTATION.md#9-demo-walkthrough) still needs live speech input. The chat test
uses three independent browser sessions and covers one moderation decision. The map test checks point selection
and the resulting query even when external map tiles are unavailable. The [business review demo](../../DOCUMENTATION.md#review-a-business-after-a-hire)
has [API tests](../../src/test/java/app/kaaj/ApplicationFlowTests.java) and
[component tests](../src/features/reviews/BusinessPage.test.tsx). The default 13 exclude this journey.
The [19 December verification](../../DOCUMENTATION.md#7-verification--benchmarks) also verified hiring,
an anonymous public review, editing and deletion in Edge. It also exercised the job deadline controls
and the 20-job generator under the development profile.

## Run the tests

Start Docker and configure the root `.env` using the [local setup instructions](../../DOCUMENTATION.md#local-development).
Use a PowerShell session with Java 25, Node.js 24 or later and npm available. Run these commands from the repository root.
If the launcher has already started PostgreSQL, skip the `docker compose up -d` command.

```powershell
.\mvnw.cmd -Pweb -DskipTests package
docker compose up -d
Set-Location web
npx playwright install chromium
npm run e2e
```

To run with an existing Edge installation, skip the Chromium install and set `$env:KAAJ_E2E_BROWSER="msedge"`
in PowerShell before running `npm run e2e`. Rebuild the jar after changes to the app.

## Job offer evaluation

The two tests in [offer-check.e2e.ts](offer-check.e2e.ts) exercise local OCR, a covered image, transcript
correction, fee clarification and the narrow Bangla layout. The longer [benchmark](offer-benchmark.e2e.ts)
is opt-in. It takes the [100 fictional messages](offer-benchmark.tsv) through the packaged checker, including
50 PNG or JPEG scans. It runs without a Gemini key and uses four fictional seeker accounts. No test changes
the normal per-account request limit.

After packaging the app and starting the database, run the following from `web/` using PowerShell.

```powershell
$env:KAAJ_OFFER_BENCHMARK = 'true'
npm.cmd run e2e -- offer-benchmark.e2e.ts offer-check.e2e.ts --trace off
Remove-Item Env:\KAAJ_OFFER_BENCHMARK
```

To run the [separate 100-offer validation set](offer-validation.tsv) on the same packaged app,
repeat the command with `$env:KAAJ_OFFER_BENCHMARK = 'validation'`. The test checks that none of the
full messages in this set also occur in the development benchmark. Both sets deliberately include
20 altered copies of the same fictional templates to test retrieval.

The JSON output at `target/offer-benchmark.json` or `target/offer-validation.json` contains the simulated input, actual transcript,
first risk decision, reasons, quote checks and closest-match result. The test requires at least 45 of
50 scams flagged, at most five of 50 ordinary offers flagged, and the intended closest example for
at least 16 of the 20 altered copies. Every warning must be grounded in the submitted text. An unclear
result stays in its original group, and the test counts it separately. No follow-up answers or transcript
corrections affect the score.

To compare revisions to the decision rules after both runs, set
`$env:KAAJ_OFFER_BENCHMARK = 'replay'` and repeat the Playwright command. The replay submits the
recorded fictional transcripts to the packaged API with Gemini off. The results go to separate
`*-replay.json` files under `target/` so that the first-run scores remain available. A replay
measures changes to decisions on known inputs. It does not reevaluate OCR or measure performance
on unseen offers.

The separate [live evaluation](../../src/test/java/app/kaaj/trust/internal/OfferCheckEvalTests.java)
sends 12 additional fictional offers to Gemini. It reads `GEMINI_API_KEY` from the shell or the root
`.env` and enables the checker only in the test process. Run it from the repository root with Docker running.

```powershell
.\mvnw.cmd test "-Dtest=OfferCheckEvalTests" "-Dai-eval=true"
```

Check the model answer count in the report. Missing credentials or Docker can cause a skip, and
rules-only fallbacks do not count as live answers.

## Test isolation

`global-setup.ts` prepares the app for each run.

- It discovers the published database port through `docker compose port db 5432` and uses the root `.env` for
  the database password.
- Each run drops and recreates `kaaj_e2e`. The database name must start with `kaaj_e2e`. The development
  database `kaaj` stays untouched.
- It starts `target/kaaj-*.jar` on port 8092 by default and stops the test server after the run.
- Email delivery stays off. Tests read sign-up codes from `target/e2e/backend.log` and use fictional
  `@e2e.kaaj.test` addresses, including a separate admin. Uploads go to `target/e2e/uploads`.
- The backend gets an empty Gemini key, so matching and screening use local rules.

Setup uses the API for profiles, approvals and job posts. Playwright drives the screens under test.
After a failure, run `npx playwright show-report` in `web/` to see the steps, screenshots and trace.

| Optional environment setting | Default |
| --- | --- |
| `KAAJ_E2E_PORT` | 8092 |
| `KAAJ_E2E_DATABASE` | `kaaj_e2e` |
| `KAAJ_E2E_BROWSER` | Playwright Chromium |
