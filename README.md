<img align="right" width="40%" src="web/src/assets/kaaj-workers-960.webp" alt="A courier, a garment worker and a construction worker in Bangladesh">

# <img src="web/public/favicon.svg" width="32" alt=""> Kaaj — The Job

**নিজের ভাষায় কাছাকাছি কাজ খুঁজুন।**

A bilingual job marketplace built for everyday and blue-collar workers in Bangladesh. Compare real pay, shifts, and travel distance before applying to verified employers—with one saved profile and **always free for workers** (*চাকরিপ্রার্থীদের জন্য সবসময় বিনামূল্যে*).

Kaaj opens in **Bangla**, switches to **English** anytime, and understands **Banglish** search.

**[Try Live App](https://kaaj-rz0l.onrender.com)** · **[Explore AI Assistants](#ai-assistants-for-job-seekers)** · **[Key Features](#built-for-every-role)** · **[Run Locally](#run-locally)** · **[Deploy](#deploy-on-render)**<br clear="both">

> **Live Demo:** [kaaj-rz0l.onrender.com](https://kaaj-rz0l.onrender.com) *(hosted on Render's free tier—if the app has been idle for 15 minutes, the first load takes ~1 minute to wake up).*

---

## Why Kaaj?

Most job boards are designed around English PDFs and corporate CVs. Everyday workers—drivers, electricians, garment operators, delivery riders, technicians, security guards, and helpers—need answers to three practical questions right away:

- **What does it actually pay?** Every listing states a clear daily, weekly, or monthly wage in Taka (৳).
- **Can I get there and work the shift?** Distance from home (or any map pin) and day/night/rotational shifts are shown up front.
- **Is this employer safe?** Businesses are reviewed by admins, job posts go through automated scam screening, and workers can privately check outside job offers for upfront-fee scams.

---

## AI Assistants for Job Seekers

Kaaj includes three practical AI assistants designed for low-friction mobile use—and every single one works **with or without an AI API key** through deterministic local rules. Click any screenshot to enlarge or open a walkthrough below.

| [Conversational Search](#1-conversational-job-search) | [Guided Voice Profile](#2-guided-voice-profile) | [Private Offer Check](#3-private-job-offer-check) |
| :---: | :---: | :---: |
| [![A day shift in Mirpur paying ৳22,000–24,000 a month](demo/readme/search.png)](demo/readme/search.png) | [![Reviewing six years of experience and a monthly pay range before saving](demo/readme/profile.png)](demo/readme/profile.png) | [![Kaaj highlights a kit fee and asks who pays](demo/readme/offer.png)](demo/readme/offer.png) |

### 1. Conversational Job Search

Describe what you want in everyday Bangla, Banglish, or English—then refine one detail at a time without losing your earlier filters.

<details>
<summary><strong>Try an example search</strong></summary>

Open `/jobs`, select **Describe the job you want**, and try:

```text
Mirpur e diner shift e driver er kaj chai. Mashe kom pokkhe 20 hajar taka.
```

Kaaj extracts **Driver**, **Mirpur**, **Day shift**, and a **guaranteed minimum of ৳20,000/month** into editable chips in a shareable URL ([try these filters live](https://kaaj-rz0l.onrender.com/jobs?occupation=driver&area=Mirpur&wageMin=20000&guaranteed=true&shift=DAY)).

Follow up with `৫ কিলোমিটারের মধ্যে দেখাও।` to pick a starting pin on the map, or send `3 km` to adjust only the radius. Regular keyword and filter search remain one tap away.

</details>

### 2. Guided Voice Profile

Instead of filling a long form, workers can answer short spoken questions in Bangla or English—one step at a time—and review every change before saving.

<details>
<summary><strong>See how a guided interview works</strong></summary>

Sign in as a job seeker and open **Fill by voice → Guide me step by step** (`/seeker/profile/voice`). Workers can speak or type answers, hear questions read aloud, skip questions, and correct earlier answers in natural speech:

> আমার নাম রহিম। আমি পাঁচ বছর ধরে গাড়ি চালাই।  
> মিরপুরে। মাসে ২০ থেকে ২৫ হাজার টাকা চাই।  
> দিনের শিফটে। আর অভিজ্ঞতা পাঁচ বছর নয়, ছয় বছর।

Before saving, Kaaj shows a clear side-by-side comparison against the existing profile and asks for confirmation on sensitive updates like pay or phone number. Recordings are never stored.

</details>

### 3. Private Job Offer Check

Received a suspicious WhatsApp or Facebook job message? Paste the text or scan a screenshot locally in the browser to spot upfront-fee scams, urgency pressure, and reused scam wording—with exact highlighted evidence.

<details>
<summary><strong>See how follow-up context changes the risk level</strong></summary>

Take this outside offer:

> মিরপুরে প্যাকেজিংয়ের কাজ। যোগদানের আগে কিটের জন্য ২,৫০০ টাকা। আজই নিশ্চিত করুন।

Kaaj spots the kit fee and asks **who pays**:
- **"I have to pay before starting"** → **High risk.** Flags the upfront payment and same-day pressure, quoting the exact words behind each warning.
- **"The employer covers the kit"** → **Check carefully.** Removes the payment warning while keeping the urgency warning on **আজই** (*"today"*).

Screenshot OCR runs **100% locally in the browser** using bundled Tesseract.js models (Bangla + English)—the image never leaves the worker's device, and workers can mask personal details before scanning. Private checks are never saved or reported automatically.

</details>

---

## Built for Every Role

| Role | What you can do |
| --- | --- |
| **Job Seeker** | Search in Bangla/Banglish/English with map distance, browse explainable **Jobs for you** matches, build a profile by voice or form, upload optional private training certificates, check outside job offers, apply in one click, chat once shortlisted, and review businesses after being hired. |
| **Employer** | Submit business details for admin verification, turn one short sentence into a bilingual job post draft, manage closing dates and openings, compare applicants ranked by explainable fit (or order received), shortlist, chat, schedule interviews, and hire. |
| **Admin** | Verify employers and training certificates, investigate automated scam-screening holds and user-reported posts or chat messages, manage accounts with timed re-registration blocks, and keep an audit trail for every moderation action. |

### Trust, Safety & Accessibility Highlights

- **Bilingual & mobile-first:** Designed down to 360 px mobile screens with 44 px+ touch targets, Bangla-friendly line heights, Bangla/Latin digit support, and lakh-formatted Taka amounts.
- **Privacy by design:** Public posts hide contact details; chat masks phone numbers; uploaded images are re-encoded to strip EXIF/GPS metadata; government IDs and driving licences are kept out of scope.
- **Graceful offline & rule fallbacks:** Every AI feature (matching, job drafting, scam screening, conversational search, voice parsing, offer checks) works with transparent local rules even when Gemini is not configured.
- **Fast & verified:** 700+ automated tests across backend, frontend, and end-to-end browser flows; on 1,000 live jobs, local database search completes in **42 ms (p95)** and personalized feed ranking in **193 ms (p95)**.

---

## Tech Stack

| Layer | Technologies |
| --- | --- |
| **Frontend** | React 19, TypeScript, Vite, Tailwind CSS, React Query, React Router, i18next, Leaflet, Tesseract.js (local bundled OCR) |
| **Backend** | Java 25, Spring Boot 4, Spring Modulith (11 bounded modules), Spring Security (session + SPA CSRF + Google OAuth2), Spring AI |
| **Database** | PostgreSQL 18, PostGIS (spatial distance search), `pgvector` (`halfvec` HNSW matching), `pg_trgm` (fuzzy & Banglish search), Flyway |
| **AI & Messaging** | Google Gemini (optional), deterministic multilingual rules, Server-Sent Events (live chat & notifications), Brevo / Resend / Gmail SMTP |
| **Deployment** | Multi-stage Docker (`node:24-slim` → Temurin 25 JDK → non-root Temurin 25 JRE) & Render Blueprint (`render.yaml`) |

---

## Run Locally

Start the entire stack (PostgreSQL 18 + PostGIS/pgvector, Spring Boot API, and Vite web app) with one command—**no Gemini key or external accounts required**:

| OS | Command |
| --- | --- |
| **Windows (PowerShell)** | `.\start.cmd` |
| **Windows (CMD)** | `start.cmd` |
| **macOS / Linux** | `sh start.sh` |

Open the **Frontend ready** URL printed in the terminal (default `http://localhost:5173`). Sign-up verification codes appear in `target/generator-backend.log` under `[DEV EMAIL]` by default.

<details>
<summary><strong>Manual setup, sample jobs, Gmail & Google Sign-In</strong></summary>

- **Prerequisites (manual run):** JDK 25, Node.js 24+, and Docker with Compose. Copy [`.env.example`](.env.example) to `.env` and fill in `DB_PASSWORD` and `KAAJ_CODE_SECRET` (16+ chars), plus optional `KAAJ_ADMIN_EMAIL` / `KAAJ_ADMIN_PASSWORD` and `GEMINI_API_KEY`.
- **Run separately:**
  ```sh
  docker compose up -d db
  ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
  ```
  In a second terminal:
  ```sh
  cd web && npm ci && npm run dev
  ```
- **Single self-contained jar:** `./mvnw -Pweb -DskipTests package` bundles the React app inside `target/kaaj-0.0.1-SNAPSHOT.jar`.
- **Generate 20 bilingual sample jobs:** Run `node scripts/generate-jobs.mjs` with a local employer account (requires the `dev` profile).
- **Optional Gmail / Google Sign-In:** Run `.\configure-gmail.ps1` or `.\configure-google.ps1` on Windows, or configure `MAIL_*` and `GOOGLE_CLIENT_*` in `.env` (see [`.env.example`](.env.example)).

</details>

---

## Deploy on Render

Kaaj includes a ready-to-use [Dockerfile](Dockerfile), [`application-prod.yml`](src/main/resources/application-prod.yml), and Render Blueprint ([`render.yaml`](render.yaml)) tuned for **Render's free tier** (PostgreSQL 18 in Singapore, 512 MB RAM JVM tuning, PostgreSQL-backed file uploads so photos persist without a paid disk, and Brevo/Resend HTTPS email delivery over port 443).

1. In **Render Dashboard → New → Blueprint**, connect this repository.
2. Fill in `KAAJ_ADMIN_EMAIL`, `KAAJ_ADMIN_PASSWORD`, and optionally your email (`KAAJ_MAIL_FROM` + `BREVO_API_KEY` or `RESEND_API_KEY`), `GEMINI_API_KEY`, and `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` (`KAAJ_CODE_SECRET` is auto-generated).
3. If enabling Google Sign-In, add `https://<your-service>.onrender.com/login/oauth2/code/google` under **Authorized redirect URIs** in Google Cloud Console.

---

## Documentation & Team

- [Full Documentation (Product, Architecture, APIs & Demo)](DOCUMENTATION.md) · [15-Minute Demo Walkthrough](DOCUMENTATION.md#9-demo-walkthrough) · [Browser E2E Tests](web/e2e/README.md)

Built by **Group 08 (CSE471)** — **Md. Imran Ali** · **Shafin Ahmed** · **Ahsan Habib**

<img src="web/src/assets/kaaj-skyline.svg" alt="" width="100%">
