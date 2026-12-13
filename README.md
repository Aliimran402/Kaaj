# Kaaj

## Submit 20 bilingual jobs as an employer

Use Java 25, Node.js 24.2 or later, Docker Desktop and a configured local `.env`. In PowerShell
from the `Kaaj` folder, run this command once per batch.

```powershell
node .\scripts\generate-jobs.mjs
```

The launcher starts Docker Desktop if needed, runs `docker compose up -d db`, starts Spring Boot with
the `dev` profile and runs `npm run dev` in `web`. It installs frontend dependencies with `npm ci` if
Vite is missing. It waits for all three services before prompting. Services stay running after the
command exits and later runs reuse them. Startup logs are in `target/generator-backend.log` and
`target/generator-frontend.log`.

1. Enter the email for the local employer account that should own the jobs.
2. Enter its password at the hidden prompt. A successful sign-in immediately submits the batch.
   Invalid credentials and non-employer accounts receive `Email doesn't exist.` and create no posts.
3. Check the status summary or sign in to [My jobs](http://localhost:5173/employer/jobs) in your browser.
   The generator signs its own session out. Your browser session is separate.

The account needs a business profile. Kaaj holds posts as drafts until the employer is verified.
Normal screening applies, so some posts may be under review. Published posts appear in
[job search](http://localhost:5173/jobs). The batch endpoint is available only in the `dev` profile.

Each successful run adds 20 posts with different occupations and locations, drawn from 30 occupations
and 24 neighbourhoods. Each has Bangla and English titles and duties, skills, a map pin, openings,
working hours, a daily or monthly wage range and a deadline 7–30 days away. The mix includes
full-time, part-time and temporary work. A repeated role and location gets a bilingual team number
if either title already exists. The whole batch commits together. Earlier posts are preserved.

Pay and coordinates are illustrative. Edit `scripts/jobs/catalog.mjs` to customize the examples.

### Manual startup

The launcher normally handles startup. To run the same services yourself, open PowerShell in
`Kaaj` and start Docker Desktop if it is stopped. Port 8081 works when Apache uses 8080.

```powershell
docker desktop start
docker compose up -d db
$env:SERVER_PORT = '8081'
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

In a second PowerShell window in `Kaaj`, start the frontend.

```powershell
cd web
if (!(Test-Path node_modules\vite)) { npm ci }
$env:KAAJ_BACKEND = 'http://127.0.0.1:8081'
npm run dev
```

Run the generator in a third terminal from `Kaaj`. It checks ports 8080 and 8081 for the Kaaj dev
backend and uses 5173 for the frontend.

Run the generator checks without writing to the database with `node --test scripts/jobs/generate.test.mjs`.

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
