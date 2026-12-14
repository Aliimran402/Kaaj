# Kaaj demo script (CSE471, Group 08)

One story through all 12 features, about 15 minutes. Karim runs a transport business and needs a pickup driver.
Rahim drives a pickup and lives nearby. Jamal is a cook in Sylhet, a poor fit. An admin keeps everyone safe. Each step
names its feature, what to click, and what to point out.

The same story runs automatically, without the AI:

- `ModuleThreeFlowTests`, through the API.
- `web/e2e`, in a browser: sign-up, "Jobs for you", apply, ranked applicants.

If something breaks live, those tests show the step works.

## The day before

1. Put the Gemini key in `.env` (`GEMINI_API_KEY`). Use made-up people and documents only: the free tier may keep what
   it is sent. Without a key every AI step falls back to Kaaj's rules (say so when it happens).
2. Start it: `docker compose up -d`, then `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"` and, in `web/`,
   `npm run dev`. Open <http://localhost:5173>. To run it as one app instead, see "Run as one app" in the README.
3. Check the AI before the demo:

   ```
   .\mvnw.cmd test "-Dtest=*EvalTests" "-Dai-eval=true"
   ```

   Note the scores for the slides: documents M1-1, drafts M3-5, scam screening M3-6, voice M3-3 and matching M3-1.
4. Prepare:
   - Three browser windows, all with the same accounts every time: Karim (normal), Rahim (private window), admin
     (another browser profile). The admin is `KAAJ_ADMIN_EMAIL` from `.env`.
   - [Rahim’s fictional private training certificate](demo/rahim-training-certificate.pdf). Use Rahim Uddin as his profile name.
   - A spare account without a profile for the role-change demonstration. Use Chrome or Edge for live speech input.
   - Jamal's account, with a cook's profile in Sylhet, who has applied to nothing yet.
5. Sign-up codes go to the backend terminal in dev (`[DEV EMAIL] code for …`). Keep it visible, or turn Gmail on with
   `configure-gmail.ps1`.

## The story

### 1. Sign-up and Bangla first (Module 1)

- Rahim opens Kaaj. It is in Bangla by default; switch to English and back.
- **Sign-up:** Rahim creates a job seeker account. He types the code from the terminal and is signed in as soon as the
  6th digit is in.

### 2. Profile by voice (M3-3, M1-2)

- Rahim: **My profile → Fill by voice**. Say: "Amar nam Rahim Uddin. Ami 5 bochor pickup chalai. Tongi te thaki. Mashe 18
  hajar taka chai, diner shift."
- Point out: the suggestions (name, occupation, years, wage, shift, area) are only suggestions. Rahim checks each one
  and saves. What he didn't say is listed for next time.
- Rahim sets his home on the map, adds the skill "Light vehicle driving", and saves.

### 3. A private training certificate (M1-1)

- Rahim opens **Training certificates**, chooses **Private training certificate**, and uploads the demo PDF.
- Show the holder, course, certificate number and badge. If AI is unavailable, open **Documents to review** as the admin, compare the private certificate with the profile, choose the pickup driver trade and approve it.

### 4. A verified business (M1-3)

- Karim: **Business profile**, enter the business name, type, address and contact details. **Save information → Submit profile for review**.
- Admin: **Employer verification**, open Karim Transport, **Approve**. Karim's page shows "Verified".

### 5. A post from one sentence (M3-5, M2-3), screened (M3-6)

- Karim: **My jobs → Post a job**. In the assistant, write "Need 2 pickup drivers in Tongi, Tk 16,000-20,000 a month,
  8am to 4pm".
- Point out: the draft has the wage, hours, openings, place and both languages, plus questions for what is missing.
  Karim uses the draft, sets the place on the map, and submits.
- Point out: screening ran the rules (and the AI check, with a key). The post is live at once.
- Now show a scam: a new post with "Registration fee Tk 2,000 before joining". It is **blocked**, never shown to job
  seekers, and waits in the admin's queue.

### 6. Search and apply (M2-1, M2-2)

- Signed out, open **Find jobs**: filters for wage, distance, shift and type, and the post on the map.
- Rahim: **Jobs for you** (M3-1). Karim's post is first, with short reasons: has the skill, 0 km away, the pay meets his
  expectation, day shift suits him. Change the travel distance and the list follows.
- As soon as Karim publishes, have Jamal apply **before Rahim**. Use Jamal’s own browser session.
- Rahim opens the post and clicks **Apply with my Kaaj profile**. No CV needed. Show **My applications**.

### 7. Ranked applicants (M3-2)

- Karim: **My jobs → the post → Applicants**. Rahim is first with a high match score: why he fits, the skills he has,
  and his private training certificate. Jamal is second, with what he lacks.
- Switch to **Applied first**: Jamal moves up. That is the order the list would have without the ranking.
- Karim opens Rahim and clicks **Shortlist**.

### 8. Notifications and chat (M3-4)

- Rahim's bell changes without a reload. The notification opens the chat.
- Karim writes "Call me on 01712-999888". Rahim sees the number hidden: phone numbers stay inside Kaaj.
- Karim then writes "Pay a registration fee of Tk 500 before you start".

### 9. Keeping it safe (M3-6)

- Rahim: **Report** on that message.
- Admin: **Moderation**. Open the reported message and show:
  - the messages before it in the chat, and who sent it;
  - for the blocked scam post: the rule hits and the AI's answer.
- **Remove the message**. In Rahim's and Karim's chats it now reads "Kaaj removed this message after a report."
- **Users**:
  - Suspending an employer ends their session and pauses their other posts. Reactivating gives the posts back as paused.
  - Change the spare account’s role. The decision is recorded in the audit log.

### 10. A closed post

- If Karim was suspended, reactivate him and sign in again. Karim closes the post. Its link (from Rahim's applications or saved jobs) now says the post is closed instead of
  "not found".

## Close with the tests

- **Backend:** run `.\mvnw.cmd test` (Testcontainers, so Docker must be running). Real PostgreSQL, sessions and CSRF.
  `ModularityTests` checks the module boundaries.
- **Web:** run `npm test` in `web/` (Vitest).
- **Browser:** run `npm run e2e` in `web/` (Playwright, its own database and port; see `web/e2e/README.md`).
- **AI evaluation sets:** use the scores from step 3 of the day before.

## If something goes wrong

- **The AI is slow, out of quota or offline:** every AI step falls back to the rules. The page says so ("AI is still
  matching your profile…", the draft from the template, the document waiting for an admin).
- **No sign-up code:** it is in the backend terminal. **Send a new code** works after its countdown.
- **The ranking looks off:** "Jobs for you" works from the profile. Check that Rahim's home is set on the map, and his
  skills, wage and shift are filled.
