<img align="right" width="39%" src="web/src/assets/kaaj-workers-960.webp" alt="A courier, a garment worker and a construction worker in Bangladesh">

# <img src="web/public/favicon.svg" width="32" alt=""> Kaaj

**নিজের ভাষায় কাছাকাছি কাজ খুঁজুন।**

Find work close to home in Bangladesh. Compare pay, shifts and travel distance, then apply to a verified employer with one saved profile.

Kaaj opens in Bangla. Switch to English anytime or search in Banglish.

**[Run locally](#start-kaaj-locally)** · **[15-min demo](DEMO.md)** · **[700 checks](#project-status)**<br clear="both">

## Try the three assistants

Select a screenshot to enlarge it or open a walkthrough below. All examples use fictional data.

| [Search](#conversational-search) | [Profile](#guided-voice-profile) | [Offer check](#check-an-outside-job-offer) |
| :---: | :---: | :---: |
| [![A day shift in Mirpur paying ৳22,000–24,000 a month](demo/readme/search.png)](demo/readme/search.png) | [![Reviewing six years of experience and a monthly pay range before saving](demo/readme/profile.png)](demo/readme/profile.png) | [![Kaaj highlights a kit fee and asks who pays](demo/readme/offer.png)](demo/readme/offer.png) |

### Conversational search

<details>
<summary><strong>01 &nbsp; Find a day shift in Mirpur for at least ৳20,000 a month</strong></summary>

Anyone can open `/jobs` and choose **Describe the job you want**. Try this in Banglish.

```text
Mirpur e diner shift e driver er kaj chai. Mashe kom pokkhe 20 hajar taka.
```

Kaaj applies four filters — driver, Mirpur, day shift and a guaranteed minimum of ৳20,000 per month.
A job paying ৳16,000–22,000 falls below that minimum because the starting wage is too low. A regular pay target checks the upper end of the range.

**Narrow the search.** Send `৫ কিলোমিটারের মধ্যে দেখাও।` Choose a starting point on the map,
then **Show results**. Send `3 km` to change only the radius. Use **Start over** to clear the filters.

[Open the four filters on localhost:5173](http://localhost:5173/jobs?occupation=driver&area=Mirpur&wageMin=20000&guaranteed=true&shift=DAY)
if your local app uses the default frontend port. Results depend on published jobs.

Guests use local rules. When Gemini is configured, a signed-in job seeker can choose to send a
message for interpretation. Keep personal details out of searches. Only the confirmed filters
appear in the shareable URL. The ordinary keyword box remains available.

</details>

### Guided voice profile

<details>
<summary><strong>02 &nbsp; Correct five years of experience to six before saving</strong></summary>

Sign in as a job seeker and open **Fill by voice → Guide me step by step** at `/seeker/profile/voice`.
Choose Bangla. Speak or type one reply at a time. Use **Read aloud** to hear a question where supported.

> আমার নাম রহিম। আমি পাঁচ বছর ধরে গাড়ি চালাই।
>
> মিরপুরে। মাসে ২০ থেকে ২৫ হাজার টাকা চাই।
>
> দিনের শিফটে। আর অভিজ্ঞতা পাঁচ বছর নয়, ছয় বছর।

Choose **Review answers**. Check for six years of experience, Mirpur as the preferred area, the day
shift and ৳20,000–25,000 per month. A skipped experience question stays blank. “No experience” records zero.

Select the pay, phone number and replacements you approve. **Fill my profile form** opens the editor.
Only **Save** changes the profile.

Browser speech recognition can use an external service. When configured, Gemini can receive the
answer and recording. Editing the words sends only the text. Kaaj stores no recording. Use
fictional details for a demo.

</details>

### Check an outside job offer

A worker receives this message about a packaging job in Mirpur. The kit costs ৳2,500. **Who pays?**

> মিরপুরে প্যাকেজিংয়ের কাজ। যোগদানের আগে কিটের জন্য ২,৫০০ টাকা। আজই নিশ্চিত করুন।

<details>
<summary><strong>03A &nbsp; I have to pay before I start</strong></summary>

**High risk.** The checker highlights the upfront payment and the pressure to confirm today.
It quotes the words behind each warning. Similar wording in a fictional scam alone cannot establish fraud.

</details>

<details>
<summary><strong>03B &nbsp; The employer covers the kit</strong></summary>

**Check carefully.** The payment warning disappears. The word **আজই** (“today”) stays highlighted
because the short deadline still puts pressure on the worker.

</details>

<details>
<summary><strong>Try both answers in Kaaj or check a screenshot privately</strong></summary>

Sign in as a job seeker, open **Check a job offer** at `/seeker/offer-check` and paste the message above.
Choose **Check offer** and answer the payment question. Select **Edit offer** and run it again
to compare the other answer.

For a screenshot, choose one JPG or PNG up to 4 MB and 16 megapixels. Drag over private details before
choosing **Read text**. The first scan downloads about 8 MB of OCR files from Kaaj. The browser reads
Bangla and English locally. The image stays on your device. Check the transcript against the masked
preview, correct the amounts and remove personal details before submitting up to 3,000 characters.
If readings of a Bangla amount disagree, Kaaj opens the preview for comparison.
A follow-up resubmits the text with your answer.

The checker works with rules and PostgreSQL alone. For a Gemini review of fictional samples,
set `KAAJ_OFFER_AI_ENABLED=true` and `GEMINI_API_KEY`, restart the backend and tick the Gemini
option for that offer. Kaaj removes common contact details before sending the text to Google.
Automatic masking can miss personal details. A timeout falls back to the rules. Checks and follow-up
answers count toward the default limit of 30 requests per account per hour on each server.
Kaaj does not save these offers, add them to the examples or file a report.

See the [evaluation instructions](web/e2e/README.md#job-offer-evaluation) for the fictional offers,
browser checks and opt-in live Gemini test.

</details>

## Project status

**20 December 2026** · [All 12 course features](PROJECT_CONTEXT.md#at-a-glance) and the private offer checker
are on `main`. [PR #17](https://github.com/Aliimran402/Kaaj/pull/17) is open for conversational search and
guided profiles. Use `conjob-intvoice` to try all three assistants together.

**700 checks passed** in the [19 December 2026 verification](TEST_REPORT.md) of `b1fb21e`.
The frontend count is from the full rerun. The offer benchmarks and supplemental checks are separate.

| Suite | Passed |
| --- | ---: |
| [Backend](src/test/java/app/kaaj) | 358 |
| [Frontend](web/src) | 304 |
| [Startup and generator](scripts/jobs) | 18 |
| [Browser flows in Edge](web/e2e/README.md) | 13 |
| [Live Gemini evaluations](TEST_REPORT.md#live-gemini-results) | 7 |

<details>
<summary><strong>What did the three assistants get right?</strong></summary>

- **Md. Imran Ali · Conversational search.** All 100 scenarios matched every expected filter across
  170 turns. These scripted checks used ten templates across ten locations.
- **Shafin Ahmed · Guided voice profile.** All 63 facts matched across ten transcripts. A separate
  synthetic English recording and correction also passed. Rehearse spoken Bangla with a real microphone.
- **Ahsan Habib · Private offer checks.** The initial validation flagged 47/50 fictional scams and
  0/50 ordinary offers. After changes to the rules, a repeat on the same set flagged 49/50 and 0/50.

On 1,000 published jobs, 95% of searches finished within **42 ms** and 95% of feed rankings within
**193 ms**. These local timings exclude rendering and live model calls.

[Evaluation methods](AI_UPGRADE_PLAN.md#how-the-team-will-measure-success) ·
[Full results and commands](TEST_REPORT.md#reproduce-the-repository-tests) ·
[Submission checklist](TEST_REPORT.md#submission-checklist)

</details>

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

**No Gemini key is required for a first run.** Guests can search and job seekers can type profile answers.
The offer checker works with local rules. See [local settings](#local-settings) for optional AI features.

<details>
<summary><strong>First run on a new computer</strong></summary>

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

</details>

### Automatic dependency repair

<details>
<summary><strong>What happens if an installation fails?</strong></summary>

Run the same startup command after a failed install. The launcher checks npm, Java and the Java
compiler, and replaces damaged local runtimes with verified downloads. Before starting Vite it
checks the dependency tree, package entry files and native bindings. If a check fails, it restores
packages from `web/package-lock.json` with `npm ci`. If the installation or validation fails,
the launcher restores the previous packages.

For Maven download failures the launcher retries once with forced updates. For a damaged Maven
distribution or archive it downloads fresh copies into `target/kaaj-maven` and reuses that cache
on later launches. The original startup log is saved with a `.failed` suffix before the retry.

</details>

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

## From application to hire

| Who | What to try |
| --- | --- |
| **Job seeker** | Compare nearby work, see why a job matches, apply with a saved profile and track decisions in **My applications**. |
| **Employer** | Select **Hiring? Post a job**, submit the business for approval, draft a bilingual post and compare applicants by fit or application order. |
| **Admin** | Review businesses and certificates, investigate flagged jobs and reported messages, and record a reason for each moderation decision. |

Shortlisting opens a private chat. An employer can schedule an interview and make a hiring decision.
After a hire, the worker can [review the business](#business-reviews).

### Employer approval and training certificates

Employers save their business and contact details, then submit the profile for admin review. Job seekers
can upload private vocational or training certificates. Job requirements and badges use the trade covered
by the certificate. Kaaj excludes government-issued documents and does not require a driving licence.
Try the [fictional training certificate](demo/rahim-training-certificate.pdf) in the [demo](DEMO.md).

<details>
<summary><strong>Upgrading an existing database</strong></summary>

If Flyway has already applied higher versions and skipped `V111`
or `V131`, enable out-of-order migration for the upgrade. The `dev` profile enables it automatically.
`V111` makes certificate uploads safe to retry. `V131` allows employer review without attachments.
`V370` retires older document types, removes licence requirements from posts and clears affected
reminders and matching data. Historical attachments remain inaccessible through the app.

</details>

### Business reviews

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

### Submit 20 bilingual jobs as an employer

With Node.js 24+ on PATH, run this once per batch from the `Kaaj` folder.

```sh
node scripts/generate-jobs.mjs
```

Use an employer account with a business profile. The generator uses the [local launcher](#start-kaaj-locally)
settings and can start services directly with JDK 25+, npm and Docker Compose. Each database needs
its own employer account. The batch endpoint requires Spring's `dev` profile.

<details>
<summary><strong>Submit a batch, verify publication or troubleshoot HTTP 405</strong></summary>

1. Enter the email for the local employer account that should own the jobs.
2. Enter its password at the hidden prompt. A successful sign-in immediately submits the batch.
   Invalid credentials and non-employer accounts receive `Email doesn't exist.` and create no posts.
3. Check the status summary or open the **My jobs** link printed by the generator.
   The generator signs its own session out. Your browser session is separate.

Kaaj holds posts as drafts until the employer is verified. Normal screening applies, so some posts
may need review. Published posts appear at `/jobs`. If a manually started jar returns HTTP 405 for
`POST /api/v1/employer/jobs/demo-batch`, restart the local jar with `--spring.profiles.active=dev`.

Each successful run adds 20 posts with different occupations and locations, drawn from 30 occupations
and 24 neighbourhoods. Each has Bangla and English titles and duties, skills, a map pin, openings,
working hours, a daily or monthly wage range and a deadline 7–30 days away. The mix includes
full-time, part-time and temporary work. A repeated role and location gets a bilingual team number
if either title already exists. The whole batch commits together. Earlier posts are preserved.

Pay and coordinates are illustrative. Edit `scripts/jobs/catalog.mjs` to customize the examples.

</details>

## Developer guide

| Explore | Built with |
| --- | --- |
| [Web app](web/src/features) | React 19, TypeScript, Vite, Tailwind CSS and Leaflet |
| [API](src/main/java/app/kaaj) | Java 25, Spring Boot 4, Spring Modulith and Spring AI |
| [Database](src/main/resources/db/migration) | PostgreSQL 18, PostGIS, pgvector and pg_trgm |
| [AI features](AI_UPGRADE_PLAN.md) | Gemini, local parsing rules and Tesseract.js |
| [Tests](requirement.md#local-setup-and-tests) | JUnit, Testcontainers, Vitest and Playwright |

### Manual startup

<details>
<summary><strong>Run Spring Boot and Vite in separate terminals</strong></summary>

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

</details>

### Run as one app

<details>
<summary><strong>Build a single jar with the web app included</strong></summary>

For a demo or a server, build one jar that contains the web app. In development you still run two servers, the backend and Vite.

1. From the `Kaaj` folder, build the jar. The first build downloads its own Node into `target/node`. The build then runs `npm install` and `npm run build` in `web`. With Docker running, leave out `-DskipTests` to run the tests too.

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

</details>

### Email verification with Gmail

<details>
<summary><strong>Send sign-up codes to an inbox</strong></summary>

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
   Set-Location web
   npm ci
   npm run dev
   ```

5. Open [the local web app](http://localhost:5173), choose **Create account**, and register a fresh address you control. Enter the latest code from its inbox, then sign out and sign back in with your password. If Gmail delivery fails, check the sender's App Password and outbound access to port 587.

</details>

### Sign in with Google

<details>
<summary><strong>Configure Google OAuth for local development or a deployment</strong></summary>

1. In [Google Auth Platform](https://console.cloud.google.com/auth/overview), select your Kaaj project. Complete **Branding** with the app name and contact email. Select **External** under **Audience** if people outside your Google Workspace will use Kaaj. While testing, add the Google accounts you will use as test users if prompted.
2. Under **Clients**, create a **Web application** client. For the Vite development server, add `http://localhost:5173/login/oauth2/code/google` under **Authorized redirect URIs**. If you open the bundled app directly on a backend port, add that exact origin plus `/login/oauth2/code/google` as another URI. Production uses your public HTTPS origin. Behind a reverse proxy, have it overwrite the forwarded host and scheme with the public values, restrict direct access to the backend, and set `SERVER_FORWARD_HEADERS_STRATEGY=framework` so Spring builds the same callback.
3. Download that Web client's JSON to a private folder outside Git. Run the following in the backend checkout that serves your web app or Android app. Repeat for each backend you run. The script updates only the two Google OAuth settings in its ignored `.env`. Restart that backend. On a hosted server, set `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` in the server's private environment.

   ```powershell
   powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File .\configure-google.ps1
   ```

4. In the **same Google Cloud project**, add an **Android** OAuth client with package `app.kaaj.android` and the SHA-1 of the certificate that signed the installed APK. Use `.\gradlew.bat :app:signingReport` from the Android project's `android` directory for your debug certificate. For Google Play releases, register the Play App Signing certificate as another Android client. In the Android app’s **Server address** setting, the emulator reaches your computer at `10.0.2.2`. For example, use `http://10.0.2.2:8081` for a web backend running on port 8081, or `http://10.0.2.2:1027` for the standalone app backend. The app obtains the public Web client ID from the selected backend and opens Android Credential Manager. Use an Android device with an added Google account and Google Play services, or a Google Play emulator image. [Android sign-in setup](https://developer.android.com/identity/sign-in/credential-manager-siwg-implementation)
5. For a new account, open **Create account**, choose Job seeker or Employer, and select **Continue with Google**. Sign out, then use **Continue with Google** on the login screen. Both clients can use the same account when they point to the same backend and database. Existing verified Gmail and Google Workspace accounts keep their Kaaj roles. A previously unlinked third-party email or administrator account uses its original sign-in method.

</details>

## Project guide

[Product](PRODUCT.md) · [Requirements](requirement.md) · [Architecture and progress](PROJECT_CONTEXT.md) · [Browser tests](web/e2e/README.md) · [Demo script](DEMO.md)

**CSE471 · Group 08** &nbsp; Md. Imran Ali · Shafin Ahmed · Ahsan Habib

<img src="web/src/assets/kaaj-skyline.svg" alt="" width="100%">
