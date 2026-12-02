# LearnForFree

LearnForFree brings lessons, quizzes, live classroom polls, and progress together so students can see what to study next. Teachers organize any subject into courses and units, and a saved quiz question can also become a live classroom poll—while a C++17 calculation engine handles grading, vote tallies, progress metrics, and next-page navigation behind a Java 17 web backend.

<img width="1360" height="960" alt="home" src="https://github.com/user-attachments/assets/04094f48-25a0-4356-87f6-9eab6d9e0460" />

## Live Deployment & Cloud Infrastructure

* **Live URL:** `https://learnforfree.uz`
* **Domain & DNS:** `.uz` domain (`learnforfree.uz`) registered via aHOST (`clients.ahost.uz`) using DNS Manager (`A` record pointing to `74.148.49.12`)
* **Cloud Compute VM:** Microsoft Azure Virtual Machine (`learnforfree-vm`, Ubuntu 24.04.5 LTS) with public IP `74.148.49.12`
* **Network Security:** Azure Network Security Group (`learnforfree-vm-nsg`) allowing inbound TCP on ports `22` (SSH), `80` (HTTP), and `443` (HTTPS), alongside Ubuntu `ufw` host firewall configured for `80/tcp` and `443/tcp`
* **Reverse Proxy & TLS:** Nginx listening on port `80` (and `443` via Certbot / Let's Encrypt), reverse-proxying incoming traffic to the Java 17 server on `127.0.0.1:8080`
* **Database & Storage:** Atomic local file storage (`data/`) paired with Supabase cloud database support

## System & Visual Architecture

```text
+-----------------------------------------------------------------------------+
|                        CLIENT LAYER (Browser / UI)                          |
|  - Landing ("The open classroom.") & Course Library ("C++ For Beginners")   |
|  - Authentication ("Welcome back" Sign-in / Sign-up) & Live Classroom Poll  |
|  - HTML, CSS & JavaScript (lesson text import, forms, responsive styling)   |
+--------------------------------------+--------------------------------------+
                                       | HTTPS (443) / HTTP (80)
                                       v
+-----------------------------------------------------------------------------+
|                 CLOUD EDGE & REVERSE PROXY (Azure + Nginx)                  |
|  - aHOST DNS Manager (learnforfree.uz -> 74.148.49.12)                      |
|  - Azure VM (learnforfree-vm, Ubuntu 24.04.5 LTS) + NSG + ufw (80 / 443)   |
|  - Nginx Reverse Proxy -> forwards to 127.0.0.1:8080                        |
+--------------------------------------+--------------------------------------+
                                       | HTTP (127.0.0.1:8080)
                                       v
+-----------------------------------------------------------------------------+
|                     JAVA 17 APPLICATION LAYER (Maven JAR)                   |
|  - HTTP Server & Route Dispatcher (courses, units, lessons, quizzes, polls) |
|  - Account & Session Management (including owner account setup)               |
|  - LivePoll & ClassQuestion (round isolation, A/B/C votes, duplicate guard) |
|  - Store.java (atomic temp-file write + move into data/)                    |
|  - Calculator.java (spawns child process, writes stdin, parses stdout)       |
+------------------+----------------------------------------+-----------------+
                   | ProcessBuilder / stdin & stdout        |
                   v                                        v
+------------------------------------+     +----------------------------------+
|     C++17 ENGINE (./target/grade)  |     |  PERSISTENCE & CLOUD SERVICES    |
|  - main(argc, argv) + std::cin     |     |  - data/ (accounts, courses,     |
|  - QuizResult (grading & grade)    |     |    lessons, student submissions) |
|  - PollTally (A/B/C tallies & %)   |     |  - Supabase (cloud DB support)   |
|  - CourseProgress & Next Page      |     +----------------------------------+
+------------------------------------+
```

## How the program works

<img width="1773" height="1154" alt="program-flow" src="https://github.com/user-attachments/assets/3b9a11ff-2a30-429e-9229-34c36a38595d" />

When a student submits a quiz, Java loads the answer key and sends it with the student's answers to C++. The calculator returns the number correct, the percentage, and the letter grade. Java turns that result into an HTML page and the browser displays it.

## A live classroom question

The teacher opens a saved question. Students choose A, B, or C. The host can close the vote and reveal the correct answer.

<img width="1360" height="985" alt="live-poll" src="https://github.com/user-attachments/assets/b2f51619-361e-407c-9329-075fbe31775c" />

## How C++ and Java connect

* **Process Execution (`Calculator.java`):** Java launches the compiled C++17 executable (`./target/grade`) as an external process and attaches to its standard input and output streams.
* **Data Exchange (`stdin` / `stdout` / `argv`):**
  * C++ `main` reads command-line arguments through `argv` and/or standard input (`std::cin`).
  * Java writes answer keys, student submissions, poll votes, or progress inputs to the C++ process's standard input and reads calculated results back from its standard output (`std::cout`).
  * C++ outputs plain, deterministic tokens (such as correct count, percentage, and letter grade) so Java can parse them directly without heavy serialization overhead.

## Java classes & package structure (`src/main/java/learnforfree/`)

| Class / Component | Role in LearnForFree |
|---|---|
| **HTTP Server & Routing** | Starts the Java 17 web server on port `8080`, maps routes, and dispatches student, teacher, and classroom requests. |
| **Accounts & Auth** | Manages sign-in, sign-up, sessions, and initial `owner` account creation (`java -jar target/learnforfree-1.0.jar owner`). |
| **Courses, Units & Lessons** | Models courses, units, ordered lessons, and teacher lesson-text import workflows. |
| **Quizzes & Questions** | Stores saved quiz questions, answer keys, student submissions, and grading requests. |
| **Live Polls (`LivePoll`, `ClassQuestion`)** | Checks the active round ID, tracks who already voted in a round, records `A`/`B`/`C` choices, and reveals answers when closed. |
| **`Calculator.java`** | Starts the compiled C++ program, sends inputs over standard I/O, and reads outputs for grading, vote counts, progress, and next-page routing. |
| **`Store.java`** | Reads and saves persisted files in `data/`, writing to a temporary file before moving it into the final location to protect saved lessons and records. |

## Tools and file structure

We use IntelliJ IDEA as the IDE, Java 17 for the website, C++17 for calculations, and Maven to build both parts. HTML and CSS define the pages. JavaScript lets a teacher import lesson text.

```text
pom.xml                         Maven build settings
src/main/java/learnforfree/      Server, accounts, teaching tools, storage, polls and C++ bridge
src/main/cpp/grade.cpp           Quiz, poll, progress and navigation algorithms
src/main/resources/pages/       Sign-in and sign-up HTML
src/main/resources/assets/      CSS, JavaScript, images and fonts
images/                         README screenshots and program flowchart
data/                           Saved accounts, courses and student work
target/                         Compiled Java and C++ programs
```

## C++ concepts and algorithms

| Job | How the code does it |
|---|---|
| Grade a quiz | A `QuizResult` object loops through two strings and compares letters at matching positions. It rejects invalid letters or unequal lengths. |
| Count votes | `PollTally` uses three array positions for A, B, and C. Each vote adds one to its position. With zero votes, all percentages are zero. |
| Measure progress | `CourseProgress` uses a set of finished lesson IDs, a map from unit to course, and a `Count` structure holding finished and total lessons. |
| Choose the next page | A function finds the current lesson in an ordered vector. It returns the next lesson, the unit quiz, or the course page. |

Functions receive strings by `const` reference when they only need to read them. The `main` function reads its command-line arguments through `argv`. C++ uses standard input and output to exchange values with Java. `Store.java` handles the saved files.

## Compile and run

Install JDK 17, Maven, and a C++17 compiler available as `c++`. From the project folder:

```sh
mvn package
# First installation only: create the owner account
java -jar target/learnforfree-1.0.jar owner
# Start the website and open the address printed in Terminal
java -jar target/learnforfree-1.0.jar
```

### Sample inputs

| Command | Output | Meaning |
|---|---|---|
| `./target/grade ABC ACC` | `2 66 D` | Two of three answers match. The whole-number score is 66%. |
| `./target/grade ABC ABC` | `3 100 A` | All three answers match. |

## Development milestones and contributions

| Milestone | Member | Code responsibility |
|---|---|---|
| Application foundation | Saidmuxammadxon Odilov | Maven build, Java request routing and file storage |
| Teacher workflow | Abdukayumov Asilbek | Course and unit editing, lesson forms and quiz-question forms |
| Calculation and integration | Saidmuxammadxon Odilov | Java-to-C++ communication, grading, poll counts and course progress |
| Website interface | Abdukayumov Asilbek | Page layouts, form controls and mobile styling |
| Classroom workflow | Both members | Connect saved questions, voting and results in the website |

## Challenges and solutions

- **Calling C++ from Java.** `Calculator.java` starts the compiled program, sends inputs and reads its output.
- **Keeping votes in the right round.** `LivePoll` checks the round ID and `ClassQuestion` remembers who already voted.
- **Protecting saved lessons.** `Store.java` writes to a temporary file before moving it into the final location.

## Future improvements and conclusion

The next goals are AWS hosting and support for several simultaneous classrooms. The current application lets a teacher reuse one question for individual assessment and live feedback, while students can track progress through the course.

## Authors

- Saidmuxammadxon Odilov — 260474
- Abdukayumov Asilbek — 260493
