# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users

Kaaj serves blue-collar workers in Bangladesh who want to find work close to home. A worker needs
to know what a job pays, whether the shift fits and how far they would have to travel before applying.

Employers need to describe a vacancy, compare applicants and arrange interviews. Admins review
businesses and training certificates, investigate reports and manage accounts.

## Product Purpose

Kaaj connects workers with verified employers. A worker can find a suitable opening, apply with
one saved profile and follow the employer’s decision. An employer can see why an applicant fits,
contact shortlisted workers and make a hiring decision.

## Positioning

Workers can search in Bangla, Banglish or English, see pay before applying and use their Kaaj
profile in place of a CV. A pickup driver can search for “ড্রাইভার” or “draiver”, check the daily
or monthly wage in taka and see how far the job is from home when a location is available.
“Jobs for you” explains the match using the worker’s skills, travel radius, wage expectations and
preferred shifts. Employers see both the strengths and gaps in each application.

## Operating Context

- **Finding work.** Anyone can browse live posts at `/jobs`. Signed-in job seekers can save jobs,
  build a profile by typing or speaking, apply to open posts and track progress in “My applications”.
  A worker can withdraw before a final decision and reapply while the post is open.
- **Hiring.** Employers can draft a post while awaiting business approval. A short description can
  become a bilingual draft for the employer to check. Employers can compare applicants by fit or
  application order, shortlist them, arrange an interview with a time and place, then hire or decline.
- **Communication.** Shortlisting opens a chat for that application. A decline or withdrawal makes it
  read-only. Notifications tell each person about relevant changes in their chosen language.
- **Review.** Admins examine flagged posts and reported messages in context. Moderation decisions
  include a reason and an audit record.

## Capabilities and Constraints

- An admin verifies an employer’s business and contact details. Publication requires approval,
  a stated wage and screening. Posts asking workers for fees can be blocked. People can report
  both posts and messages.
- Workers can submit private vocational or training certificates. A verified badge applies to the
  specific trade. Government IDs, trade licences and driving licences are outside Kaaj’s verification scope.
- Public posts omit contact details. Chat masks phone numbers and other contact information.
  The hiring employer can see the applicant’s phone number in an opened application until withdrawal.
- AI assistance is optional. Without Gemini, matching and screening use recorded facts and rules,
  job drafts use templates, workers can type a transcript and admins review certificates.
  Match explanations use translated phrases tied to the underlying facts.

### First visit

Lead with finding work and give employers a direct way to post a job. On a phone, balance
quick comparison of pay, location and shifts with short guidance for people who are new to online job search.

## Brand Commitments

The product name is **Kaaj** and the full title is **Kaaj – The Job**. The public promise is
“Always free for workers” (চাকরিপ্রার্থীদের জন্য সবসময় বিনামূল্যে). Use the role and action names in
the [Bangla](web/src/i18n/bn.ts) and [English](web/src/i18n/en.ts) copy. The existing identity assets
are the [logo](web/src/components/Logo.tsx) and [favicon](web/public/favicon.svg). The [project rules](requirement.md#rules)
record the team’s Figma commitments.

## Evidence on Hand

- The [submission test report](TEST_REPORT.md) records the tested code, measured outcomes and open checks.
  [Requirements](requirement.md) and [project context](PROJECT_CONTEXT.md) describe the workflows.
  [Browser scenarios](web/e2e/README.md) show which journeys run automatically.
- [The demo](DEMO.md), [sample certificate](demo/rahim-training-certificate.pdf) and
  [job catalogue](scripts/jobs/catalog.mjs) use fictional examples. Sample wages and locations are
  illustrative. Evaluation results apply to the tested samples only.

## Product Principles

1. Give workers enough information to judge a job before asking them to apply. Include the pay
   period, shift, location and employer’s verification status.
2. Let people check and correct what Kaaj heard or drafted before they save or submit it.
   Ask for missing facts, especially wages.
3. Explain why a match appears. Ranking changes the order of applicants and keeps every applicant
   available for review. Employers make the hiring decision.
4. Be precise about trust. Say what was verified, who can see private information and how to report a concern.

## Accessibility & Inclusion

- Start in Bangla and support English throughout, including validation, errors and notifications.
  Preserve the language choice when storage is available.
- Accept Bangla and Latin digits. Display numbers in the selected language with lakh grouping.
  Keep common spelling variants searchable and allow typed input when speech capture is unavailable.
- Every page must work at 360 px wide with touch targets of at least 44 px. Preserve keyboard focus
  visibility, the skip link and room for Bangla vowel signs and conjuncts. The
  [text contrast target](web/src/index.css) is at least 4.5 to 1 for normal text.
