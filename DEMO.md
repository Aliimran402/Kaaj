# Kaaj demo script (CSE471, Group 08)

One story through all 12 features, about 15 minutes. Karim runs a transport business and needs a pickup driver.
Rahim drives a pickup and lives nearby. Jamal is a cook in Sylhet, a poor fit. An admin keeps everyone safe. Each step
names its feature, what to click, and what to point out.

Rehearse on `conjob-intvoice` at `b1fb21e` or a revision containing both assistant fixes.
At the 19 December check, `origin/main` lacked the two assistants. The ten steps cover the 12 original course features.
The [December additions](#optional-december-demos) cover guided profiles, conversational search, private offer checks and reviews after a hire.
Time a rehearsal on the presentation machine, including the microphone, chat and admin actions.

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

- Rahim opens Kaaj in Bangla. Switch to English, show the worker and employer paths in **How Kaaj works**,
  then switch back. If time permits, filter **Latest jobs** by job type and open the full results.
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

## Optional December demos

### Build a profile one question at a time

Use a fictional job seeker with a blank profile. Open **Fill by voice → Guide me step by step**.
Choose Bangla and try **Read aloud** if available. Answer with the worker's three lines in
[Shafin's example](AI_UPGRADE_PLAN.md#2-interactive-voice-profile-assistant). Try typing after
denying microphone access. In **Review answers**, check six years, day shift and Mirpur as the
preferred area. The home field should still be empty. Tick the monthly Tk 20,000–25,000 range
and open the form. Leave without saving, then reopen the profile to confirm nothing changed.

### Change only the distance

Open **Find jobs → Describe the job you want**. Enter “Mirpur e diner shift e driver er kaj chai.
Mashe kom pokkhe 20 hajar taka.” A listing starting at Tk 16,000 should be excluded even if it pays
up to Tk 22,000. Send “৫ কিলোমিটারের মধ্যে দেখাও।” Pin a point in Mirpur and choose **Show results**.
Enter “3 km” and verify that all the other filters stay in place. If no posts qualify, remove pay
by typing “বেতন বাদ দিন” and open a matching live post when available.

### Check a job offer from outside Kaaj

In Rahim's session, open **Check a job offer**. Leave the Gemini option off. Select **Paste text**
and use this fictional message, or take a screenshot of it, choose **Screenshot** and select **Read text**.
Check that the amount reads ২,৫০০ before submitting.

> মিরপুরে প্যাকেজিংয়ের কাজ। যোগদানের আগে কিটের জন্য ২,৫০০ টাকা। আজই নিশ্চিত করুন।

1. Select **Check offer**. Point out **More information needed** and the question about who pays.
2. Choose **Yes, I have to pay first**. The result changes to **High risk**. Show the quoted text
   and Rahim's answer separately.
3. Select **Edit offer → Check offer → No, the employer covers it**. The payment warning clears.
   **Check carefully** remains because the message presses Rahim to decide today. This private check
   files no report about the sender.

### Review a business after a hire

Use a separate fictional hire or insert this step after the message removal in step 9, before suspension.

1. In **Applicants**, Karim opens Rahim's application and selects **Hire**.
2. Rahim follows **My applications → Hired → Review this business**. On the business page, choose
   **Review this business**, select four stars, enter “The shift matched the advertised hours.”
   and choose **Publish review**.
3. Open the business page in a signed-out window. Show the rating and comment without the worker's
   account details. Point out the separate admin verification badge. Rahim can edit or delete his review.

## Close with the tests

The [19 December verification](TEST_REPORT.md) at `b1fb21e` passed 358 regular backend tests,
304 frontend tests on rerun, 18 script tests, 13 default Edge scenarios and seven live Gemini tests.
On 1,000 published jobs, search took 42 ms at p95 and ranking took 193 ms. The target was 500 ms.

Choose the evidence that fits the demo. All examples were fictional.

| Feature | Result to show |
| --- | --- |
| Conversational search | All 100 scripted searches matched their intended filters. Ten templates covered ten locations and 70 follow-ups. |
| Guided voice profile | 63/63 facts matched across ten text transcripts. Synthetic English audio and a typed correction also passed. Demonstrate the actual microphone separately. |
| Outside offer checks | Gemini returned 12/12 expected decisions. The local checker flagged 47/50 scams and 0/50 ordinary offers in the [original validation](AI_UPGRADE_PLAN.md#evaluation-results-on-18-december-2026). On the same examples after improvements it flagged 49/50 and 0/50. |
| Private certificates | All five fields matched on 30/30 certificates. |
| Matching | The expected job ranked first for 8/8 profiles by combined score. |
| Job drafts | 93/93 facts matched across 15 prompts with zero invented wages. |
| Job post screening | Rules and Gemini flagged 12/12 scams, including seven missed by rules alone, and held 0/12 legitimate posts. |

The [reproduction steps](TEST_REPORT.md#reproduce-the-repository-tests) and [AI plan](AI_UPGRADE_PLAN.md)
explain the test conditions and the limits of these scores.

## If something goes wrong

- **Gemini is slow or unavailable** — show the template draft, rules-based matching or admin review and
  tell the audience which fallback is active.
- **No sign-up code** — check the launcher log, backend terminal or test inbox as described above.
  **Send a new code** works after its countdown.
- **The ranking looks off:** "Jobs for you" works from the profile. Check that Rahim's home is set on the map, and his
  skills, wage and shift are filled.
