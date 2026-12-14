# Kaaj

## Employer approval and training certificates

Employers save their business and contact details, then submit the profile for admin review. Seekers can upload private vocational or training certificates. Job requirements and badges use the trade covered by the certificate. Kaaj excludes government-issued documents from these workflows.

When upgrading a database that already ran migrations above V131, enable Flyway out-of-order migration for the upgrade (the dev profile does this locally). V131 enables profile-only review. V370 retires older document types, removes licence requirements from existing posts, and clears affected reminders and matching data. Historical attachments remain inaccessible through the app. The [demo script](DEMO.md) includes a fictional private certificate.

## Submit 20 bilingual jobs as an employer

Use the same command on Windows, macOS and Linux. Install a JDK 25, Node.js 24 or later with npm,
and Docker Desktop or Docker Engine with Compose. From the `Kaaj` folder, run this once per batch.

```sh
node scripts/generate-jobs.mjs
```

The launcher locates the checkout from the script path. It tries to start Docker if necessary,
starts PostgreSQL, runs Spring Boot with the `dev` profile using the included Maven wrapper, and
starts Vite. It runs `npm ci` when Vite is missing. On Linux the current user needs permission to
use Docker. The first run may download dependencies.

On a fresh checkout without a local `.env`, the launcher creates one with random values for missing
`DB_PASSWORD` and `KAAJ_CODE_SECRET`. It preserves existing files. If you are reconnecting to an existing
database, restore its original secrets first. Each new local database needs its own employer account.
Optional mail, Google, AI and initial admin settings are in `.env.example`.

Use the addresses printed in the terminal. The launcher prefers database port 5433, backend ports
8080 or 8081, and frontend port 5173. If occupied, it chooses free ports and remembers them in
`target/generator-ports.json`. Services stay running and later runs reuse them. To require particular
ports, set `KAAJ_DB_PORT`, `KAAJ_BACKEND_PORT` or `KAAJ_FRONTEND_PORT` in your shell or local `.env`.
Shell values override the same keys in the file. Startup logs are in `target/generator-backend.log`
and `target/generator-frontend.log`.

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

### Manual startup

The launcher normally handles startup. To start the services manually, first configure your
`.env`, start Docker and run `docker compose up -d db` in `Kaaj`. Then use the commands for your
shell in separate terminals. These examples assume ports 8081 and 5173 are free.

**Windows PowerShell**

```powershell
$env:SERVER_PORT = '8081'
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

```powershell
cd web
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

Run the generator in a third terminal from `Kaaj`. For different manual ports, set the matching
port preferences in that terminal.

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
