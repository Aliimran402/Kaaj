# Kaaj

Kaaj connects job seekers in Bangladesh with verified employers. Job seekers can find nearby work,
apply with their profile and chat with employers. Employers can post jobs and compare applicants.
The web app opens in Bangla and also supports English.

## Project status

**19 December 2026 · Tested on `conjob-intvoice` at `b1fb21e`.** All 12 original course features are implemented.
The [December updates](PROJECT_CONTEXT.md#december-updates) added public [business reviews](#business-reviews)
after a hire and a private way to [check an outside job offer](#check-an-outside-job-offer).
The [two new assistants](#find-jobs-and-build-a-profile) support follow-up searches and guided profile answers.
Guests can search from the homepage, filter **Latest jobs** by job type and explore **How Kaaj works**
as a worker or employer. **Hiring? Post a job** opens registration with Employer selected.

- The [submission test report](TEST_REPORT.md) records 358 regular backend tests, 304 frontend tests
  on rerun, 18 script tests, 13 default Edge scenarios and seven live Gemini tests passing.
  The offer benchmark, validation and replay also passed.
- At verification, GitHub's feature branch lacked the two assistant fixes and `main` lacked both assistants.
  Use the tested source for the [15-minute demo](DEMO.md). Check the [submission checklist](TEST_REPORT.md#submission-checklist)
  for the microphone rehearsal, report and slides.

See the [feature list and architecture](PROJECT_CONTEXT.md#at-a-glance), [implementation requirements](requirement.md)
and [test commands](requirement.md#local-setup-and-tests).

## Start Kaaj locally

From the project folder, run the command for your machine.

| System | Command |
| --- | --- |
| Windows PowerShell | `.\start.cmd` |
| Windows Command Prompt | `start.cmd` |
| macOS or Linux | `sh start.sh` |

Open the **Frontend ready** URL printed by the launcher. It starts Docker, waits for PostgreSQL,
starts the Spring Boot API with the `dev` profile, then checks the Vite page and its connection to the API.
Rerunning the command reuses healthy services. The launcher creates an empty development database on
first use.

To try the app, choose **Create account**. By default, the development server writes the six-digit
sign-up code to `target/generator-backend.log` under `[DEV EMAIL]`. If you enabled
[Gmail delivery](#email-verification-with-gmail), check your inbox instead. For employer approval,
[configure the first admin](#local-settings). To add sample posts, run the [job generator](#submit-20-bilingual-jobs-as-an-employer).

The first run needs internet access for any missing dependencies.

- The launcher uses Node.js 24+ with npm and a JDK 25+. If either is missing, it downloads and checks
  the corresponding runtime under `target/tools` on x64 and ARM64. The Maven wrapper fetches Maven
  and the Java dependencies.
- Windows uses WinGet to install Docker Desktop. macOS uses Homebrew. On Ubuntu, Debian and Fedora,
  the launcher can install Docker Engine and Compose using APT or DNF. It can also use an existing
  Docker Desktop or Engine installation. Other distributions need Docker with Compose on PATH.
- Complete any administrator or Docker Desktop first-run prompts. If the installer requires a reboot,
  run the same command after restarting. On Linux the launcher may ask for `sudo` for package installation,
  starting Docker, or access to the local Docker socket.

### Automatic dependency repair

Run the same startup command after a failed install. The launcher checks npm, Java and the Java
compiler, and replaces damaged local runtimes with verified downloads. Before starting Vite it
checks the dependency tree, package entry files and native bindings. If a check fails, it restores
packages from `web/package-lock.json` with `npm ci`. If the installation or validation fails,
the launcher restores the previous packages.

For Maven download failures the launcher retries once with forced updates. For a damaged Maven
distribution or archive it downloads fresh copies into `target/kaaj-maven` and reuses that cache
on later launches. The original startup log is saved with a `.failed` suffix before the retry.

### Local settings

On a fresh checkout without a `.env`, the launcher generates `DB_PASSWORD` and `KAAJ_CODE_SECRET`
if needed. It preserves an existing `.env`. If either setting is missing, supply it in the root
`.env` or shell. Restore the original settings before reconnecting to an existing database.
Keep `.env` out of Git. See [`.env.example`](.env.example) for the available settings.

- **First admin** — set `KAAJ_ADMIN_EMAIL` and `KAAJ_ADMIN_PASSWORD` to your own values. Use at least
  eight characters for the password. At startup, Kaaj creates the account only if no admin exists.
  Changing these settings later leaves the existing account unchanged.
- **Live AI** — set `GEMINI_API_KEY` to enable Gemini. The [outside offer checker](#check-an-outside-job-offer)
  also requires a separate server setting and the worker's consent. Without a key, admins review certificates
  and other features use rules or templates. See the [live evaluation guide](PROJECT_CONTEXT.md#live-gemini-evaluations).

Restart the backend after changing these settings. Rerunning the launcher alone can reuse the running backend.

The default ports are 5433 for PostgreSQL, 8080 or 8081 for the API and 5173 for the frontend.
The launcher remembers available ports in `target/generator-ports.json`. To pin ports, set
`KAAJ_DB_PORT`, `KAAJ_BACKEND_PORT` or `KAAJ_FRONTEND_PORT` in the shell or `.env`.
Shell values take precedence. See `target/generator-backend.log` and `target/generator-frontend.log`
for startup details.

## Find jobs and build a profile

On `/jobs`, choose **Describe the job you want**. Try “Mirpur e diner shift e driver er kaj chai.
Mashe kom pokkhe 20 hajar taka.” Then send “৫ কিলোমিটারের মধ্যে দেখাও।” Choose a starting
point on the map and select **Show results**. Send “3 km” to narrow the radius. Use **Filters**
to edit the area, shift, job type or pay. A guaranteed minimum checks the lowest advertised wage.
A regular target checks the highest. **Start over** clears the search.

Guests use local rules. When Gemini is configured, a signed-in job seeker can choose to send a
message for interpretation. Keep personal details out of searches. Only the confirmed filters
appear in the shareable URL. The ordinary keyword box remains available.

Sign in as a job seeker and open **Fill by voice → Guide me step by step** at `/seeker/profile/voice`.
Choose Bangla or English, use **Read aloud** where available and speak or type an answer.
Try the [three Bangla replies](AI_UPGRADE_PLAN.md#2-interactive-voice-profile-assistant).
Skip a question or choose a detail to change. **Review answers** compares the draft with saved
values. Tick pay, mobile number and any replacements you approve. **Fill my profile form** opens
the editor. Only **Save** writes the profile.

Browser speech recognition can use an external service. When configured, Gemini can receive the
answer and recording. Editing the words sends only the text. Kaaj stores no recording. Use
fictional details for a demo.

## Check an outside job offer

Sign in as a job seeker and open **Check a job offer** at `/seeker/offer-check`. Paste a message
or choose one JPG or PNG up to 4 MB and 16 megapixels. Drag over private details before choosing
**Read text**. The first scan downloads about 8 MB of OCR files from Kaaj. The browser reads Bangla
and English locally. Review the transcript, correct the amounts and remove personal details.
The checker compares readings of uncertain amounts in Bangla and opens the masked preview when they
disagree. You can also open it manually. Check the amount against the screenshot before submitting
up to 3,000 characters. Answering a follow-up resubmits the text together with the selected answer.

For a demo, try “প্যাকেজিংয়ের কাজ। যোগদানের আগে কিটের জন্য ২,৫০০ টাকা। আজই নিশ্চিত করুন।”
Confirm that you must pay first, then choose **Edit offer**, check again and say the employer
covers the cost. The payment warning disappears while the pressure to decide today remains.
Similar wording in a fictional example never sets the risk level.

The checker works with rules and PostgreSQL alone. For a Gemini review of fictional samples,
set `KAAJ_OFFER_AI_ENABLED=true` and `GEMINI_API_KEY`, restart the backend and tick the Gemini
option for that offer. Kaaj removes common contact details before sending the text to Google.
Automatic masking can miss personal details. A timeout falls back to the rules. Checks and follow-up
answers count toward the default limit of 30 requests per account per hour on each server.
Kaaj does not save these offers, add them to the examples or file a report.

See the [evaluation instructions](web/e2e/README.md#job-offer-evaluation) for the fictional offers,
browser checks and opt-in live Gemini test.

## Employer approval and training certificates

Employers save their business and contact details, then submit the profile for admin review. Job seekers
can upload private vocational or training certificates. Job requirements and badges use the trade covered
by the certificate. Kaaj excludes government-issued documents and does not require a driving licence.
The [demo script](DEMO.md) includes a fictional private certificate.

**Upgrading an existing database** — if Flyway has already applied higher versions and skipped `V111`
or `V131`, enable out-of-order migration for the upgrade. The `dev` profile enables it automatically.
`V111` makes certificate uploads safe to retry. `V131` allows employer review without attachments.
`V370` retires older document types, removes licence requirements from posts and clears affected
reminders and matching data. Historical attachments remain inaccessible through the app.

## Business reviews

Select a business name in **Latest jobs** or follow **Business profile and reviews** on a job post.
The profile shows when the business joined Kaaj, whether an admin verified it, up to three recent
openings, and worker ratings. Admin verification and worker ratings are independent.

After a hire, the worker can open **My applications** and choose **Review this business**. Kaaj checks
the hire on the server and allows one review per worker and business. Choose one to five stars and
write a comment of 10–600 characters. The worker can edit or delete it. Reviews are public and omit
the author's account details. Avoid personal details in the comment itself.

Flyway migration `V380` stores reviews. The homepage slider shows up to six recently updated reviews.
When there are none, it displays labelled examples for fictional businesses. These examples exist
only in the browser and never affect real ratings.

## Submit 20 bilingual jobs as an employer

With Node.js 24+ on PATH, run this once per batch from the `Kaaj` folder.

```sh
node scripts/generate-jobs.mjs
```

The generator uses the same services, settings and ports as [the local launcher](#start-kaaj-locally).
The batch endpoint requires Spring's `dev` profile. If a manually started jar returns HTTP 405 for
`POST /api/v1/employer/jobs/demo-batch`, restart that local jar with `--spring.profiles.active=dev`.
It can also start the services directly if a JDK 25+, npm and Docker with Compose are installed and
accessible to your user. Each database needs its own employer account.

1. Enter the email for the local employer account that should own the jobs.
2. Enter its password at the hidden prompt. A successful sign-in immediately submits the batch.
   Invalid credentials and non-employer accounts receive `Email doesn't exist.` and create no posts.
3. Check the status summary or open the **My jobs** link printed by the generator.
   The generator signs its own session out. Your browser session is separate.

The account needs a business profile. Kaaj holds posts as drafts until the employer is verified.
Normal screening applies, so some posts may be under review. Published posts appear in job search
at `/jobs` on the frontend. The batch endpoint is available only in the `dev` profile.

Each successful run adds 20 posts with different occupations and locations, drawn from 30 occupations
and 24 neighbourhoods. Each has Bangla and English titles and duties, skills, a map pin, openings,
working hours, a daily or monthly wage range and a deadline 7–30 days away. The mix includes
full-time, part-time and temporary work. A repeated role and location gets a bilingual team number
if either title already exists. The whole batch commits together. Earlier posts are preserved.

Pay and coordinates are illustrative. Edit `scripts/jobs/catalog.mjs` to customize the examples.

## Manual startup

For manual startup, use JDK 25, Node.js 24 or later, npm and Docker with Compose.
If you have no `.env`, copy [`.env.example`](.env.example) to `.env` in the repository root.
Set `DB_PASSWORD` and a random `KAAJ_CODE_SECRET` of at least 16 characters. Replace the sample
admin credentials with your own or leave both admin settings blank. Keep existing database settings
when reusing a database.

Start Docker and run `docker compose up -d db` from the repository root. Then run the backend
and frontend in separate terminals, each starting in the repository root. These examples use ports
8081 and 5173. Open [the frontend](http://localhost:5173). In log-only mode, the sign-up code
appears in the backend terminal.

**Windows PowerShell**

```powershell
$env:SERVER_PORT = '8081'
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

```powershell
Set-Location web
if (!(Test-Path node_modules\vite)) { npm ci }
$env:KAAJ_BACKEND = 'http://127.0.0.1:8081'
npm run dev
```

**macOS or Linux**

```sh
SERVER_PORT=8081 sh ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

```sh
cd web
test -d node_modules/vite || npm ci
KAAJ_BACKEND=http://127.0.0.1:8081 npm run dev
```

To add sample jobs, run the [generator](#submit-20-bilingual-jobs-as-an-employer) in a third terminal
from the repository root. For different manual ports, set the matching [port settings](#local-settings)
in that terminal.

Run the generator checks without writing to the database with
`node --test scripts/jobs/generate.test.mjs scripts/jobs/startup.test.mjs`.

## Email verification with Gmail

New job seekers and employers register with their email and password, then enter the six-digit code sent by Kaaj. A correct code signs them in. Returning users sign in with their password. Codes expire after ten minutes. Resending requires a one-minute wait, and only the newest code is valid.

1. On the Google account that will send mail, enable [2-Step Verification](https://myaccount.google.com/security) and create an [App Password](https://myaccount.google.com/apppasswords) named `Kaaj`. Some managed accounts restrict App Passwords. [Google account help](https://support.google.com/accounts/answer/185833)
2. From the `Kaaj` folder in PowerShell, run the setup helper. Enter the sender address and paste the App Password at the hidden prompt.

   ```powershell
   powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File .\configure-gmail.ps1
   ```

   The helper updates the ignored backend `.env`, selects Gmail delivery in the dev profile, and generates a code-signing secret if needed. If it created your `.env`, fill in your database settings there. For a hosted backend, set `MAIL_USERNAME`, `MAIL_APP_PASSWORD`, and a private random `KAAJ_CODE_SECRET` on the server. Gmail uses `smtp.gmail.com:587` over STARTTLS. Local development without a sender can use `KAAJ_DEV_MAIL_LOG_ONLY=true` to display codes in the backend terminal.
3. Start the database and backend. Restart the backend after changing mail settings.

   ```powershell
   docker compose up -d
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
   ```

4. Start the frontend from a second PowerShell window in `Kaaj`.

   ```powershell
   cd web
   npm ci
   npm run dev
   ```

5. Open [the local web app](http://localhost:5173), choose **Create account**, and register a fresh address you control. Enter the latest code from its inbox, then sign out and sign back in with your password. If Gmail delivery fails, check the sender's App Password and outbound access to port 587.

## Sign in with Google

1. In [Google Auth Platform](https://console.cloud.google.com/auth/overview), select your Kaaj project. Complete **Branding** with the app name and contact email. Select **External** under **Audience** if people outside your Google Workspace will use Kaaj. While testing, add the Google accounts you will use as test users if prompted.
2. Under **Clients**, create a **Web application** client. For the Vite development server, add `http://localhost:5173/login/oauth2/code/google` under **Authorized redirect URIs**. If you open the bundled app directly on a backend port, add that exact origin plus `/login/oauth2/code/google` as another URI. Production uses your public HTTPS origin. Behind a reverse proxy, have it overwrite the forwarded host and scheme with the public values, restrict direct access to the backend, and set `SERVER_FORWARD_HEADERS_STRATEGY=framework` so Spring builds the same callback.
3. Download that Web client's JSON to a private folder outside Git. Run the following in the backend checkout that serves your web app or Android app. Repeat for each backend you run. The script updates only the two Google OAuth settings in its ignored `.env`. Restart that backend. On a hosted server, set `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` in the server's private environment.

   ```powershell
   powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File .\configure-google.ps1
   ```

4. In the **same Google Cloud project**, add an **Android** OAuth client with package `app.kaaj.android` and the SHA-1 of the certificate that signed the installed APK. Use `.\gradlew.bat :app:signingReport` from the Android project's `android` directory for your debug certificate. For Google Play releases, register the Play App Signing certificate as another Android client. In the Android app’s **Server address** setting, the emulator reaches your computer at `10.0.2.2`. For example, use `http://10.0.2.2:8081` for a web backend running on port 8081, or `http://10.0.2.2:1027` for the standalone app backend. The app obtains the public Web client ID from the selected backend and opens Android Credential Manager. Use an Android device with an added Google account and Google Play services, or a Google Play emulator image. [Android sign-in setup](https://developer.android.com/identity/sign-in/credential-manager-siwg-implementation)
5. For a new account, open **Create account**, choose Job seeker or Employer, and select **Continue with Google**. Sign out, then use **Continue with Google** on the login screen. Both clients can use the same account when they point to the same backend and database. Existing verified Gmail and Google Workspace accounts keep their Kaaj roles. A previously unlinked third-party email or administrator account uses its original sign-in method.

## Run as one app

For a demo or a server, build one jar that contains the web app. In development you still run two servers, the backend and Vite.

1. From the `Kaaj` folder, build the jar. The first build downloads its own Node into `target/node`. The build then runs `npm install` and `npm run build` in `web`. Leave out `-DskipTests` to run the tests too; they need Docker.

   ```powershell
   .\mvnw.cmd -Pweb -DskipTests package
   ```

2. Start the database and the jar from the `Kaaj` folder, so it reads `.env`. Open [the app](http://localhost:8080). The API, Google sign-in and Swagger UI keep their paths. Every other path opens the web app.

   ```powershell
   docker compose up -d
   java -jar target\kaaj-0.0.1-SNAPSHOT.jar
   ```

   On the development database, add `--spring.profiles.active=dev`. That profile applies migrations out of order, as in development. Without the setting `KAAJ_DEV_MAIL_LOG_ONLY=false`, the sign-up codes then appear in this terminal instead of being emailed.
3. For Google sign-in on this port, add `http://localhost:8080/login/oauth2/code/google` to the Web client's redirect URIs ([Sign in with Google](#sign-in-with-google), step 2). On a server behind HTTPS, also set `SERVER_FORWARD_HEADERS_STRATEGY=framework` and `SERVER_SERVLET_SESSION_COOKIE_SECURE=true`. Set the variables from `.env` in the server's private environment.

The browser tests (Playwright) run this jar on port 8092, with a database of their own. See [web/e2e/README.md](web/e2e/README.md). The demo script is [DEMO.md](DEMO.md).
