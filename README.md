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
- Strict Content-Security-Policy (no inline scripts; fonts and styles only from this site), `X-Frame-Options: DENY`, `nosniff` and a referrer policy are set.
- API responses are sent with `Cache-Control: no-store`, so learner data is never kept by a browser or a shared cache.
- Fonts are self-hosted, so visitors' requests never reach a third-party host.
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

## Roles, teaching and learning paths

There are three roles, and the server decides them from our own database (never from the sign-in token):

| Role | What they can do |
|---|---|
| **Learner** | Learn courses and paths, take quizzes, see their objectives and streak, receive announcements. |
| **Teacher** | Everything a learner can do, plus create and manage **their own** courses, lessons, quizzes, learning objectives, learning paths, and see the class progress for those courses. |
| **Admin** | Everything, for every course and path, plus learners and roles, announcements, and site analytics. |

**Making a teacher:** an admin opens **Admin → Learners**, finds the person, and sets their role to *Teacher*. The person then signs in on the **Teacher** tab of the sign-in page, which opens the teaching console at `/teacher`.

**Teacher tools**
- **Courses:** units, lessons (Markdown with a live preview), quizzes, videos and files. Each course belongs to the teacher who made it.
- **Learning objectives:** what a learner should know by the end of a course. Lessons are tagged with the objectives they teach, and learners see a checklist that ticks off as they complete those lessons.
- **Classes:** for each course, who is studying, how far they are, and which objectives the class has achieved. Export to CSV.
- **Learning paths:** an ordered journey through several of the teacher's courses.

**Announcements:** admins send a message to students, teachers or everyone. It appears in the bell in the header, with an unread badge, and is sent as a push notification to the matching devices. Links must be pages on this site.

**Security rules behind this:** a teacher can only change courses and paths they own (the check is in one place, `ContentManager`, and an unauthorised request gets a 404 so course IDs cannot be probed). Only admins can reorder the shared course list, send announcements, or change roles. Class reports show learners' names but not their email addresses. Announcement links are checked to be same-site paths.

Migration `V5` adds the teacher role, course ownership, objectives, learning paths and announcements. It is additive, and it assigns existing courses to the first admin.

## Scaling and caching

- **Course catalogue cache.** Learner pages read the whole published catalogue, so it is kept in memory as one snapshot (`CatalogCache`). An admin change drops the snapshot as soon as its transaction commits, so learners see edits on the next request. Every catalogue entity (`Skill`, `Unit`, `Lesson`) carries a JPA listener, so new write paths are covered automatically.
- **TTL.** A cached snapshot is also refreshed after `LFF_CATALOG_CACHE_TTL` (ISO-8601, default `PT1M`). This is only a backstop for *other* app instances, which cannot see a change made on this one. Keep it short when running several instances.
- **Indexes.** Migration `V3` indexes the public catalogue query and the dashboard's progress history. It is additive, so it is safe on a live database.
- **Admin dashboard** counts run in the database. The learner list is paged and searchable, so the page stays fast with thousands of learners.
- **Static files** are sent with `Cache-Control: no-cache`. Browsers keep a copy but revalidate it, so a deploy takes effect at once and unchanged files cost a `304` instead of a download.
- **Next steps for very large catalogues:** server-side pagination of `/api/skills`, and CDN caching of the static site.

## Daily reminders (phones and computers)

Learners get one gentle reminder a day, at a time they choose, but only if they have not learned anything yet that day. It is sent with Web Push, so it works like an app notification on Android and desktop browsers, and on iPhone and iPad once LearnForFree is added to the Home Screen.

**Set it up once per environment:**

1. Generate a key pair (keep the private key secret):

   ```bash
   npx web-push generate-vapid-keys
   ```

2. Add these to `.env` locally, and to your host's environment variables in production:

   ```
   LFF_VAPID_PUBLIC_KEY=<public key>
   LFF_VAPID_PRIVATE_KEY=<private key>
   LFF_VAPID_SUBJECT=mailto:you@example.com
   ```

3. Serve the site over HTTPS in production. Browsers only allow push on secure pages.

Without all three values, reminders stay off and the rest of the app works as normal. The reminder check runs every 5 minutes (`LFF_REMINDER_CHECK_EVERY`, default `PT5M`). Each learner gets at most one reminder per local day, and the day is claimed in the database so several app instances never send duplicates.

Streaks, XP and "today" are computed in each learner's own time zone, which the browser reports.

## Design system

The look is defined by tokens at the top of `backend/src/main/resources/static/css/app.css`: colours for light and dark mode, a 4px spacing scale, radii, shadows and motion. The brand is indigo, violet and pink, with flame orange for streaks and amber for XP. Typography is Plus Jakarta Sans, self-hosted from `static/fonts/`.

Components are plain classes, such as `.btn-primary` (the 3D button), `.today` (the daily goal card), `.ring` (progress ring), `.chip-stat` (streak and XP), `.tabbar` (the phone bottom navigation), `.console` (the admin layout), `.kpi` and `.bars`. The pages stay framework-free, with no build step.

Accessibility: text contrast meets WCAG AA and form borders reach 3:1. Every page has a "Skip to content" link. The menus close on Escape. Focus rings are kept in forced-colours mode, and motion is removed for users who prefer reduced motion.

## License

[MIT](LICENSE) © 2026 saidkhanodilov
