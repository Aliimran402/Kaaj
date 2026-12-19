# Kaaj – Three AI upgrades for job seekers

**CSE471 · Group 08 · Implementation status · 19 December 2026**

These upgrades help workers describe their experience, find suitable jobs and assess offers they receive outside Kaaj. Each member owns one feature from the interface through backend validation and testing. The assignments follow the team's [existing module responsibilities](PROJECT_CONTEXT.md#at-a-glance).

| Member | Feature | Worker benefit | Expected impact | Difficulty |
| --- | --- | --- | --- | --- |
| 1 · Md. Imran Ali | Conversational job search | Describe a job in everyday language and refine the results | High | Medium |
| 2 · Shafin Ahmed | Interactive voice profile assistant | Build a profile by answering short questions aloud | High | Medium |
| 3 · Ahsan Habib | AI job offer analysis and scam detection | Scan a screenshot, spot reused scam wording and see the evidence | High | Medium |

## Submission checks on 19 December 2026

All three upgrades are implemented on `conjob-intvoice` at `b1fb21e`. The [test report](TEST_REPORT.md)
gives the exact revision, test conditions and live scores. At verification, GitHub's feature branch
lacked both fixes and `main` lacked the two assistants.

| Owner | Evidence from this revision | What remains to measure |
| --- | --- | --- |
| Md. Imran Ali | 100/100 scripted searches matched every expected filter across 170 turns. Edge also verified a live Gemini search and a shift exclusion. | Try novel requests from workers. The 100 cases repeat ten templates across ten locations. |
| Shafin Ahmed | 63/63 facts matched across ten transcripts. Three short replies kept missing experience distinct from zero. Edge sent synthetic speech and applied a typed correction to the draft. | Rehearse with the laptop microphone. The proposed 50 conversations with varied speakers and noise are still pending. |
| Ahsan Habib | The local checker flagged 98/100 fictional scams and 0/100 ordinary offers across the two known sets. Four decisions were inconclusive. The intended example ranked first for 40/40 modified copies. | Preserve the original [47/50 validation score](#evaluation-results-on-18-december-2026) for unseen messages. Test new wording and camera photos before generalizing. |

The [proposed targets](#how-the-team-will-measure-success) distinguish these checks from future user studies.
Production outcomes such as time to apply and profile completion have yet to be measured.

## 1. Conversational job search

**Owner — Md. Imran Ali · Matching module**

**Implementation update, 19 December 2026** — Open **Describe the job you want** on `/jobs`. The [search assistant](web/src/features/jobs/ConversationSearch.tsx) applies a message to the current filters. The browser keeps only confirmed filters in the URL. Each filter can be removed or edited. Guests use Kaaj's rules. Signed-in job seekers can opt in to Gemini for a message when configured.

### Example interaction

> **Worker** — Mirpur e diner shift e driver er kaj chai. Mashe kom pokkhe 20 hajar taka.
>
> **Kaaj** — মিরপুরে দিনের শিফটে ড্রাইভারের কাজ খুঁজছি। মাসিক বেতন কমপক্ষে ২০,০০০ টাকা।
>
> **Worker** — ৫ কিলোমিটারের মধ্যে দেখাও।
>
> **Kaaj** — মিরপুরের কোন জায়গা থেকে ৫ কিলোমিটারের মধ্যে খুঁজব? ম্যাপে দেখিয়ে দিন।

### First version

- [x] Accept typed Bangla, Banglish and English on the jobs page. Extract occupation, area, pay, pay period, shift, job type and radius into editable filters.
- [x] Validate occupations and amounts on the server. Ask one short question when a place, pay period or starting point is ambiguous. Never guess coordinates.
- [x] Preserve confirmed filters between turns. Let workers change a single value, remove a filter or start over.
- [x] Retrieve published, unexpired openings through the existing search service. Keep manual search available when AI is unavailable.

**Pay check** — A range of Tk 16,000–22,000 overlaps a Tk 20,000 target. A request for **at least Tk 20,000** uses the advertised lower bound and excludes that listing. The filter sheet exposes both choices.

**Implementation and tests** — [SearchJobsPage.tsx](web/src/features/jobs/SearchJobsPage.tsx), [SearchService.java](src/main/java/app/kaaj/matching/internal/SearchService.java), [SearchQuery.java](src/main/java/app/kaaj/matching/internal/SearchQuery.java) and [JobSearchFlowTests.java](src/test/java/app/kaaj/JobSearchFlowTests.java).

**Demo check** — Change the radius from 5 km to 3 km. Confirm the occupation, pay and shift stay unchanged and every displayed result links to a real Kaaj post.

**Later enhancement** — Reuse Shafin's recording controls for spoken searches once typed follow-ups work reliably.

## 2. Interactive voice profile assistant

**Owner — Shafin Ahmed · Seeker module**

**Implementation update, 19 December 2026** — Choose **Guide me step by step** on `/seeker/profile/voice`. The [interview](web/src/features/voice-profile/interview.ts) checks the saved profile and current answers before asking the next question. **Read aloud** uses the browser's speech synthesis. The original single-note option remains available.

### Example interaction

> **Worker** — আমার নাম রহিম। আমি পাঁচ বছর ধরে গাড়ি চালাই।
>
> **Kaaj** — আপনি কোন এলাকায় কাজ করতে চান?
>
> **Worker** — মিরপুরে। মাসে ২০ থেকে ২৫ হাজার টাকা চাই।
>
> **Kaaj** — আপনি কি দিনের শিফটে কাজ করতে চান, নাকি রাতের শিফটে?
>
> **Worker** — দিনের শিফটে। আর অভিজ্ঞতা পাঁচ বছর নয়, ছয় বছর।

The review screen should show six years of driving experience, Mirpur as the preferred work area, Tk 20,000–25,000 per month and day shift. The worker's home address remains unchanged.

### First version

- [x] Start with the saved profile and a temporary draft. Ask about missing fields in the worker's chosen language. Allow skipping, typing and correcting earlier answers.
- [x] Accept several facts in one response. Preserve existing details unless the worker explicitly replaces them. Give edited text priority over an earlier recording.
- [x] Read questions aloud where the device supports it. Always display the question and provide a text box when microphone access or speech playback fails.
- [x] Show a final comparison with the saved profile. Require confirmation before applying changes to phone or pay. Save only after the worker approves the form.

**Implementation and tests** — [VoiceProfilePage.tsx](web/src/features/voice-profile/VoiceProfilePage.tsx), [VoiceReview.tsx](web/src/features/voice-profile/VoiceReview.tsx), [VoiceProfileService.java](src/main/java/app/kaaj/seeker/internal/VoiceProfileService.java) and [VoiceDraft.java](src/main/java/app/kaaj/seeker/internal/VoiceDraft.java).

**Demo check** — Correct five years to six, deny microphone access on the next turn and finish by typing. Verify that cancelling leaves the original profile untouched.

**Later enhancement** — Add an optional spoken summary so workers can check their completed profile by listening.

## 3. AI job offer analysis and scam detection

**Owner — Ahsan Habib · Trust module**

**Implementation update, 18 December 2026** — The [first version](README.md#check-an-outside-job-offer) is available to job seekers at `/seeker/offer-check`. The [retrieval test](src/test/java/app/kaaj/trust/internal/OfferCheckFlowTests.java) found the intended example among the top three for all 20 edited copies. The [browser tests](web/e2e/offer-check.e2e.ts) cover local OCR and follow-up answers.

Kaaj screens jobs submitted by employers. Ahsan’s **Check a job offer** also covers messages received outside Kaaj. A worker can select a screenshot or paste text, review what Kaaj read and see which parts resemble a known scam pattern. The worker can add missing context and see how it changes the assessment.

### Example interaction

> **Screenshot** — মিরপুরে প্যাকেজিংয়ের কাজ। যোগদানের আগে কিটের জন্য ২,৫০০ টাকা। আজই নিশ্চিত করুন।
>
> **Kaaj** — কাজ শুরু করার আগে আপনাকে কি কোনো টাকা দিতে হবে?
>
> **Worker** — হ্যাঁ, আগেই টাকা দিতে হবে
>
> **Kaaj** — উচ্চ ঝুঁকি। কাজ শুরুর আগেই আপনার কাছে টাকা চাওয়া হয়েছে। টাকা পাঠাবেন না। প্রতিষ্ঠানের পরিচয় আলাদাভাবে যাচাই করুন।

The result shows the worker why the assessment changed. The app labels evidence from the screenshot and the worker's answer separately.

| Evidence | Source | What Kaaj can conclude |
| --- | --- | --- |
| “কিটের জন্য ২,৫০০ টাকা” | Screenshot | The offer mentions a kit cost. Who pays remains unclear. |
| “হ্যাঁ, আগেই টাকা দিতে হবে” | Worker’s answer | The worker confirms a request to pay before starting. This drives the high-risk warning. |
| Similar wording in a reviewed example | Pattern library | The wording resembles an upfront kit purchase scheme. A match alone cannot establish fraud or identify the sender. |

### First version

- [x] **Read a screenshot.** Workers can paste Bangla, Banglish or English text, or choose one JPG or PNG. They can cover details on a local preview, run OCR on the device and correct the text. The editor calls out recognizable pay, cost and deadline phrases.
- [x] **Find reused offers.** PostgreSQL compares normalized wording with 13 fictional examples using `pg_trgm`. Only the closest result above the threshold appears. Similarity has no effect on the risk level.
- [x] **Check the evidence.** The server combines local rules with optional Gemini findings, discards quotes missing from the confirmed text and assigns a reason to each accepted quote. The result highlights the source passage and labels the worker’s answer separately.
- [x] **Ask one follow-up.** An unclear charge prompts a choice between paying upfront, employer coverage and being unsure. Kaaj explains the change and keeps independent warnings.
- [x] **Explain the risk.** Java assigns a risk level or requests more information. Each outcome includes a suggested next step. A low-risk result cannot guarantee legitimacy.

**Privacy and fallback** — Keep private checks separate from employer moderation. Never add a worker's message to the pattern library, retain raw uploads or automatically report a business. Redact contacts before external text analysis. If AI is unavailable or a screenshot is unreadable, offer text entry and clearly label any rules-only result.

**Implementation** — The [checker](web/src/features/offer-check/OfferCheckPage.tsx) uses [local screenshot reading](web/src/features/offer-check/ocr.ts) and [quote highlighting](web/src/lib/trust.ts). The [decision rules](src/main/java/app/kaaj/trust/internal/OfferAnalysis.java) combine shared scam patterns with [optional Gemini findings](src/main/java/app/kaaj/trust/internal/GeminiOfferReader.java). The [fictional library](src/main/java/app/kaaj/trust/internal/OfferExamples.java) is separate from test messages.

**Demo check** — Run the same screenshot twice. First confirm that the applicant must send Tk 2,500. Choose **Edit offer**, check again and select “না, প্রতিষ্ঠান খরচ দেবে”. The second result should remove the upfront payment warning while keeping the deadline warning and the same example. Change the fictional company name and amount to demonstrate how reused wording can still be detected.

**Scope for the first demo** — Use one fictional screenshot and one multiple-choice follow-up. Keep Gemini disabled for private offers. A later release could compare paraphrases across languages using embeddings and moderator-approved, anonymized examples.

### Evaluation results on 18 December 2026

The [browser benchmark](web/e2e/offer-benchmark.e2e.ts) runs in Edge with Gemini off. Each set contains 50 fictional scams and 50 ordinary offers. Half of each group goes through the screenshot reader. The rest uses text. The score uses the first decision, before any manual correction or follow-up. Medium and high count as flagged. An inconclusive answer counts separately and does not earn a detection.

| Run | Scams flagged | Ordinary offers flagged | Inconclusive | Intended example ranked first | Screenshots with a text difference |
| --- | ---: | ---: | ---: | ---: | ---: |
| [Development set](web/e2e/offer-benchmark.tsv) before fixes | 43/50 | 6/50 | 3 | 20/20 | 6/50 |
| Same set after fixes | 49/50 | 0/50 | 1 | 20/20 | 4/50 |
| [Fresh validation set](web/e2e/offer-validation.tsv) with rules frozen | 47/50 | 0/50 | 3 | 20/20 | 8/50 |

The validation set met all three numerical targets. It included 34 Bangla, 24 Banglish and 42 English messages. No full message overlapped the development set. Both sets used 20 variations of the same example library. The browser verified every warning against the submitted transcript and the highlighted text.

Of the 50 validation scams, 47 triggered warnings, one kit charge needed clarification, and two were rated low risk. The 50 ordinary offers produced 48 low-risk and two inconclusive results. OCR had misread Banglish text in both inconclusive ordinary offers.

**After validation** — The two missed offers asked an applicant to pay a representative before starting work or to top up the hiring agent’s wallet. New rules covered both requests. Replaying the 200 saved transcripts through the updated API changed only V030 and V048, both from low to high risk. The final replay flagged 98 of 100 fictional scams and none of the 100 ordinary offers. Two scams and two ordinary offers remained inconclusive. These are regression results on known inputs. The frozen validation row above remains the estimate on fresh examples.

The remaining inconclusive development case mentions a kit charge without naming the payer. The separate browser test confirms that payment by the worker triggers a high-risk warning and employer coverage removes the cost warning. A copied sentence alone never establishes fraud.

The transcript comparison ignores spacing and Unicode normalization. It counts spelling, digit and capitalization changes. After the fixes, both misread Bangla amounts in the development set matched the original screenshots. The editor lets workers compare the covered screenshot with the extracted text, including when local readings disagree.

**Live Gemini** — The [separate evaluation](src/test/java/app/kaaj/trust/internal/OfferCheckEvalTests.java) used 12 additional fictional messages. The first run produced 10 expected outcomes. After fixes for ambiguous material charges, private codes and quoted punctuation, the combined checker produced all 12 expected outcomes with 12 actual model answers. Gemini added one warning for a threat to blacklist a worker who delayed acceptance. Rules-only fallbacks earn no credit in this test.

**Limits** — These checks use synthetic messages and clean computer-generated screenshots. Blurry photos, voice notes, uncommon spellings and new fraud tactics can produce different results. The [evaluation instructions](web/e2e/README.md#job-offer-evaluation) explain how to repeat the checks.

## How the team will measure success

The [assistant browser scenarios](web/e2e/assistants.e2e.ts) run with Gemini disabled. The supplemental
search check paired the packaged interpretation API with the web filter editor and URL parser.
Its 30 single-turn and 70 two-turn cases covered English, Bangla and Banglish. The [voice API tests](src/test/java/app/kaaj/VoiceProfileFlowTests.java)
use a simulated provider for audio. The separate live exercise used synthetic English speech.
Keep independent examples for final evaluation.

| Owner | Evaluation set | Proposed target | Product outcome to track |
| --- | --- | --- | --- |
| Imran | 100 multilingual search scenarios, including follow-ups | At least 90 scenarios end with all intended filters correct | Time to first suitable job and searches ending in an application |
| Shafin | 50 recorded conversations with varied accents, devices and noise levels | At least 90% of stated fields correct before manual review. Count invented values as errors. | Profile completion rate and time to save |
| Ahsan | 50 fictional scams and 50 legitimate offers, split between screenshots and pasted text | Flag at least 45 scams and incorrectly flag at most 5 legitimate offers. Count medium and high risk as flagged. Report inconclusive results separately. | Missed scams, unnecessary warnings and corrections to extracted text |

For Ahsan’s evaluation, include 20 modified copies of example scams with changed names, amounts or locations. Aim to retrieve the correct example among the top three for at least 16 of the 20. Keep the test messages out of the reference library. Verify that every displayed warning quotes the confirmed input.

The [live voice class](src/test/java/app/kaaj/seeker/internal/VoiceReadEvalTests.java) checks transcripts and guided replies. Include spoken corrections and interruptions in the future recordings.

## Shared delivery checklist

- [x] All three screens have working flows and tests with fictional inputs.
- [x] The Spring modules validate results and the packaged app runs with Gemini disabled.
- [x] Browser tests cover the assistant flows and narrow Bangla layouts.
- [ ] Review the changes together, check the submitted revision and rehearse the joint demo on the presentation machine.
- [ ] **Before using real data** — Explain what leaves the device, use an approved processing setup and avoid logging raw messages, recordings or personal details. Use fictional examples for the course demo.

**Joint demo** — Shafin helps a worker build a profile by voice. Imran shows the worker finding a suitable job and narrowing the search. Ahsan scans a separate offer, identifies reused scam wording and shows how one answer about payment changes the risk assessment.
