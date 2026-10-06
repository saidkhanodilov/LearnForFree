# LearnForFree

*Platform where valuable resources are free and accessible.*

A free, minimalist learning platform. Admins publish **skills** made of **units** and **lessons**
(video, article or resources). Learners sign up, follow the path Khan-Academy style, and track
their progress on a personal dashboard.

```
LearnForFree/
├── backend/            Java 25 · Spring Boot 4 · Spring Security (JWT) · JPA/Hibernate · Flyway · Gradle
│   └── src/main/resources/static/   the website (HTML/CSS/JS, served by Spring Boot)
├── native/             C++17 file inspector (lff-inspect) used to vet every upload
├── Dockerfile          builds C++ + Java into one container
└── .env                your secrets (never commit)
```

## How it fits together

| Concern | Handled by |
|---|---|
| Sign up, log in, email confirmation, password reset | **Supabase Auth** (called from the browser) |
| Verifying who is calling the API | **Spring Security**, which checks each Supabase JWT (signature, issuer, audience, expiry) |
| Roles (learner / admin) | `lff.profiles.role` in our own database. Token claims are never trusted for this. |
| Data (skills, units, lessons, progress) | **Supabase Postgres**, schema `lff`, migrated by **Flyway** |
| Videos & files | **Supabase Storage**, a *private* bucket. Learners get links that expire. |
| Upload safety | **C++ `lff-inspect`** identifies files by their real bytes and reads MP4 durations |

## Security highlights

- Passwords are handled only by Supabase Auth (bcrypt). The Java API never sees them.
- The `lff` schema is not exposed through Supabase's public REST API. Row-level security is on with no policies as a second line of defence.
- Admin endpoints require `ROLE_ADMIN`, which is loaded from the database on every request.
- Strict Content-Security-Policy (no inline scripts), `X-Frame-Options: DENY`, `nosniff` and a referrer policy are set.
- Markdown is rendered on the server with raw HTML escaped and `javascript:` links stripped.
- Uploads are checked by content, not by name. Renamed executables and mismatched extensions are rejected, and text files are stored as `text/plain`.
- Video embeds are limited to YouTube (privacy-enhanced `youtube-nocookie`) and Vimeo.
- Password reset and sign-up never reveal whether an email address is registered.
- Changing or resetting a password signs out your other sessions.

---

## 1. Set up Supabase (about 10 minutes)

1. **Create a project** at <https://supabase.com/dashboard>. Choose a region close to your learners and save the database password somewhere safe.
2. **API keys:** go to *Project Settings → API Keys* and copy:
   - Project URL → `SUPABASE_URL`
   - Publishable key (`sb_publishable_…`) → `SUPABASE_PUBLISHABLE_KEY`
   - Secret key (`sb_secret_…`) → `SUPABASE_SECRET_KEY` (server only; never share it)

   Older projects show `anon` and `service_role` instead. Those work too.
3. **Database connection:** click **Connect** at the top of the dashboard and choose **Session pooler**. From that connection string:
   - `SUPABASE_DB_URL=jdbc:postgresql://<host>:5432/postgres?sslmode=require`
   - `SUPABASE_DB_USER=postgres.<project-ref>`
   - `SUPABASE_DB_PASSWORD=<your database password>`
4. **JWT keys:** open *Project Settings → JWT Keys*.
   - If the current key is an ECC/RSA signing key, you don't need to do anything.
   - If it says *Legacy JWT secret*, either migrate to signing keys (recommended) or copy the secret into `SUPABASE_JWT_SECRET`.
5. **Auth URLs:** in *Authentication → URL Configuration*:
   - Set Site URL to `http://localhost:8080` (your real domain later).
   - Add Redirect URLs `http://localhost:8080/**` and later `https://your-domain/**`.
6. **Email sign-in:** in *Authentication → Sign In / Providers → Email*:
   - Keep **Confirm email** ON.
   - Set the minimum password length to **8**.
7. **Email delivery:** Supabase's built-in mailer only sends to your own team's addresses and is heavily rate-limited. Before real users sign up, set up **custom SMTP** under *Authentication → Emails → SMTP Settings* (Resend, Brevo, Postmark and others have free tiers).
8. **Storage limit:** in *Storage → Settings*, set the global upload limit. The free plan allows up to **50 MB per file**. For longer videos, either upgrade or paste a YouTube/Vimeo link instead of uploading.

You don't need to run any SQL by hand. On first start, the app creates its tables (Flyway) and the private storage bucket.

## 2. Configure

```bash
cp .env.example .env     # already done for you; just fill in the values
```

Put your email in `LFF_ADMIN_EMAILS`. That account becomes an admin the first time it signs in.

## 3. Run locally

Requirements: JDK 25+, CMake and a C++17 compiler (Xcode command-line tools on macOS).

```bash
cd backend
./gradlew bootRun        # builds + tests the C++ inspector, then starts the site
```

Open <http://localhost:8080>, sign up with your admin email, confirm it, log in, then open **Admin**.

Other useful commands:

```bash
./gradlew test           # JUnit tests, incl. a full run against a real embedded PostgreSQL 17
./gradlew buildNative    # just the C++ tool + its tests
./gradlew bootJar        # production jar in backend/build/libs/
```

## 4. Deploy

```bash
docker build -t learnforfree .
docker run -p 8080:8080 --env-file .env learnforfree
```

Any container host works (Render, Fly.io, Railway, a VPS, and so on). After deploying:

- Set the same variables as in `.env` on the host.
- Serve the site over **HTTPS**. HSTS turns on automatically behind HTTPS.
- Add your domain to Supabase **Site URL** and **Redirect URLs**.

## Content model

```
Skill (e.g. "Core Java")            title, slug, summary, Markdown description, level, accent colour, published
 └─ Unit (e.g. "Variables & Types") title, summary, order
     └─ Lesson                      VIDEO | ARTICLE | RESOURCES, Markdown notes, video file or YouTube/Vimeo link
         └─ Resource                downloadable files (PDF, slides, code, ZIP, …)
     └─ Quiz question               multiple choice (2–6 answers, one correct) + optional explanation
LessonProgress                      which learner completed which lesson, and when
QuizAttempt                         every quiz submission: score, total, passed
```

Skills stay drafts, visible only to admins, until you tick **Published**.

### Unit quizzes

In *Admin → Content*, use **Add quiz** on any unit to write multiple-choice questions and set its
passing score (70% by default). Learners find the quiz at the end of the unit. Answers are graded
on the server, and the correct answers are only revealed after a learner submits. Learners can retake a quiz as often
as they like; the outline shows their best score and a ✓ once they pass.

## License

[MIT](LICENSE) © 2026 saidkhanodilov
