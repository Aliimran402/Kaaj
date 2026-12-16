# Kaaj demo script (CSE471, Group 08)

One story through all 12 features, about 15 minutes. Karim runs a transport business and needs a pickup driver.
Rahim drives a pickup and lives nearby. Jamal is a cook in Sylhet, a poor fit. An admin keeps everyone safe. Each step
names its feature, what to click, and what to point out.

Use `main` for the demo. It includes all 12 web features and the [PR #14](https://github.com/Aliimran402/Kaaj/pull/14)
changes merged on 14 December 2026. Time a rehearsal on the presentation machine, including the microphone,
chat and admin actions.

## Prepare for the rehearsal

1. From the project folder, run `.\start.cmd` on Windows or `sh start.sh` on macOS or Linux.
   Open the **Frontend ready** URL. See [local setup](README.md#start-kaaj-locally) or
   [run as one app](README.md#run-as-one-app).
2. For live AI features, set `GEMINI_API_KEY` in the root `.env`. If this database has no admin,
   [configure the first admin](README.md#local-settings) with `KAAJ_ADMIN_EMAIL` and `KAAJ_ADMIN_PASSWORD`.
   Restart the backend after changing settings. Keep the file and keys off the presentation screen.
   Use fictional data throughout. Kaaj accepts private certificates and reviews employer profile details.
   Government documents and driving licences are outside this demo.
3. Prepare separate browser sessions for Karim, Rahim, Jamal and the admin. Use Chrome or Edge for Rahim,
   allow microphone access and try a short recording before the presentation. Text transcript scores
   alone cannot confirm that the microphone works.
   - Give Karim an employer account. Reserve a fresh test email address for Rahim's sign-up.
   - Give Jamal a cook's profile in Sylhet and no applications to Karim's post.
   - Sign in as the existing admin. Keep a spare account without a profile for the role change.
   - Have [Rahim’s fictional private training certificate](demo/rahim-training-certificate.pdf) ready.
     Use **Rahim Uddin** as his profile name.
4. In local log-only mode, look for `[DEV EMAIL]` in `target/generator-backend.log` when using the launcher,
   or in the backend terminal for a manual start. With [Gmail delivery](README.md#email-verification-with-gmail),
   check the test inbox.
5. Practise switching sessions after shortlisting. Check message delivery, reporting, removal and the
   employer's paused posts after reactivation. Keep the [recorded results](#close-with-the-tests) for the slides.

## The story

### 1. Sign-up and Bangla first (Module 1)

- Rahim opens Kaaj. It is in Bangla by default; switch to English and back.
- **Sign-up** — Rahim creates a job seeker account and enters the six-digit code. Kaaj signs him in automatically.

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
- Wait for screening to finish. Show the published post. Kaaj checks rules first and can also ask Gemini about posts that pass those rules.
- Now show a scam: a new post with "Registration fee Tk 2,000 before joining". It is **blocked**, never shown to job
  seekers, and waits in the admin's queue.

### 6. Search and apply (M2-1, M2-2)

- Open **Find jobs** in a signed-out window. Show wage, distance, shift and job type filters, then the map.
- In Rahim's session, open **Jobs for you** (M3-1). Find Karim's post and read the reasons shown for his skills,
  distance, pay and shift. Change the travel radius and show how the list responds.
- Have Jamal apply **before Rahim** from his own session so the two sorting options produce different orders.
- Rahim opens the post and clicks **Apply with my Kaaj profile**. Show **My applications**.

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

- As Rahim, select **Report** on the fee request.
- As the admin, open **Moderation**. Show the reported message with its sender and surrounding messages.
  Open the blocked job case separately to show the rule hits and any recorded Gemini assessment.
- Return to the message report and choose **Remove the message**. Check that both participants see
  “Kaaj removed this message after a report.”
- In **Users**, change the spare account's role and explain that the decision is recorded in the audit log.
  Suspend Karim. His session ends and his live posts go offline. Reactivate him and show that those posts
  return as paused.

### 10. A closed post

Sign Karim in again and close the post. Open it from Rahim's applications or saved jobs.
Show the closed notice and confirm that applications are unavailable.

## Close with the tests

The [14 December 2026 checks](PROJECT_CONTEXT.md#verification-results) recorded 330 passing backend tests,
268 frontend tests, 18 startup and generator tests and [5 browser tests in Edge](web/e2e/README.md).
`ModuleThreeFlowTests` exercises the cross-module API flow. Playwright runs without Gemini.

Use these figures from the separate live Gemini run with fictional samples.

| Feature | Result to show |
| --- | --- |
| Private certificates | 30/30 read correctly |
| Matching | Expected job ranked first for 8/8 profiles by Kaaj's combined score |
| Voice profile | 63/63 facts from 10 text transcripts |
| Job drafts | 93/93 facts from 15 prompts, no invented wages |
| Scam screening | Rules and Gemini flagged 12/12 scams and held 0/12 legitimate posts |

See [test conditions and rerun instructions](PROJECT_CONTEXT.md#live-gemini-evaluations). These scores
apply to the samples used in this run.

## If something goes wrong

- **Gemini is slow or unavailable** — show the template draft, rules-based matching or admin review and
  tell the audience which fallback is active.
- **No sign-up code** — check the launcher log, backend terminal or test inbox as described above.
  **Send a new code** works after its countdown.
- **The ranking looks off:** "Jobs for you" works from the profile. Check that Rahim's home is set on the map, and his
  skills, wage and shift are filled.
