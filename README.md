# Kaaj

## Employer approval and training certificates

Employers save their business and contact details, then submit the profile for admin review. Seekers can upload private vocational or training certificates. Job requirements and badges use the trade covered by the certificate. Kaaj excludes government-issued documents from these workflows.

When upgrading a database that already ran migrations above V131, enable Flyway out-of-order migration for the upgrade (the dev profile does this locally). V131 enables profile-only review. V370 retires older document types, removes licence requirements from existing posts, and clears affected reminders and matching data. Historical attachments remain inaccessible through the app. The [demo script](DEMO.md) includes a fictional private certificate.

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
