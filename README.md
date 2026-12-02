# LearnForFree

**LearnForFree** brings lessons, quizzes, live classroom polls, and student progress together in one web application. Teachers organize any subject into courses and units, turn saved quiz questions into live classroom polls, and let students see what to study next—while a C++17 calculation engine handles grading, vote tallies, progress metrics, and next-page navigation behind a Java 17 web backend built with Apache Maven.

<p align="center">
  <img src="images/readmeim1.png" alt="LearnForFree Home Screen — The open classroom & Course library" width="860" />
</p>

---

## Live Deployment & Azure Cloud Infrastructure

* **Live URL:** `https://learnforfree.uz`
* **Domain & DNS:** `.uz` domain (`learnforfree.uz`) registered through **aHOST** (`clients.ahost.uz`) using DNS Manager (`A` record pointing to `74.148.49.12`)
* **Cloud Compute VM:** Microsoft Azure Virtual Machine (`learnforfree-vm`, Ubuntu 24.04.5 LTS) with public IP `74.148.49.12`
* **Network Security:** Azure Network Security Group (`learnforfree-vm-nsg`) and Ubuntu `ufw` host firewall allowing inbound TCP traffic on ports `22` (SSH), `80` (HTTP), and `443` (HTTPS)
* **Reverse Proxy & TLS:** **Nginx** running on ports `80` and `443` (with **Certbot** / Let's Encrypt), reverse-proxying incoming traffic to the Java 17 server on `127.0.0.1:8080`
* **Local Persistence:** Atomic local file storage under `data/` managed by `Store.java` on the Azure VM

---

## System & File Architecture

<p align="center">
  <img src="images/architecture.png" alt="LearnForFree System, File & C++17 Architecture on Azure" width="920" />
</p>

### How Files & Components Interact

1. **DNS & Azure Ingress:** `learnforfree.uz` resolves via **aHOST** DNS Manager to Azure VM public IP `74.148.49.12` (Ubuntu 24.04.5 LTS). Traffic passes Azure NSG / `ufw` (`22`, `80`, `443`) to **Nginx**, which proxies requests to Java on `127.0.0.1:8080`.
2. **Maven Build & Java Runtime (`pom.xml` -> `target/learnforfree-1.0.jar`):** Maven compiles Java 17 sources (`src/main/java/learnforfree/`), bundles HTML/CSS/JS/assets (`src/main/resources/`), and builds the native C++17 binary (`./target/grade` from `src/main/cpp/grade.cpp`).
3. **Local File Persistence (`Store.java` <-> `data/`):** `Store.java` reads and writes persisted accounts, courses, units, lessons, quizzes, and poll/student records in `data/`, writing to a temporary file first and atomically moving it into place so files stay safe from partial writes.
4. **Java-to-C++ Interoperability (`Calculator.java` <-> `./target/grade`):** `Calculator.java` spawns `./target/grade` as an external OS process (`ProcessBuilder`), passes inputs via arguments / standard input (`stdin`), and parses results from standard output (`stdout`).

---

## How It Works

### 1. Quiz Grading & Progress Flow
When a student submits a quiz, Java loads the answer key and passes it with the student's answers to C++ (`./target/grade`). C++ calculates the number correct, percentage score, and letter grade, sending the result back over standard I/O so Java can render the HTML page in the browser.

### 2. Authentication & Course Navigation
Students and teachers sign in through the web interface to browse courses (such as *C++ For Beginners*), complete lessons, and follow ordered unit navigation.

<p align="center">
  <img src="images/readmeim.png" alt="LearnForFree Sign-In Screen — Welcome back" width="760" />
</p>

### 3. Live Classroom Polls
A teacher opens a saved quiz question for a live classroom round. Students pick **A**, **B**, or **C**, and the host can close voting and reveal the correct answer.

---

## How C++ and Java Connect

* **Process Execution (`Calculator.java`):** Java starts the compiled C++17 executable (`./target/grade`) using `ProcessBuilder` and connects to its standard input and output streams.
* **Data Exchange (`stdin` / `stdout` / `argv`):**
  * C++ `main` reads command-line arguments (`argv`) and/or standard input (`std::cin`).
  * Java writes answer keys, student submissions, poll votes, or progress inputs to the C++ process's standard input and reads calculated results back from its standard output (`std::cout`).
  * C++ outputs plain, deterministic tokens (such as correct count, percentage, and letter grade) so Java can parse them directly without heavy serialization overhead.

---

## Java Classes & Package Structure (`src/main/java/learnforfree/`)

| Class / Component | Role in LearnForFree |
| :--- | :--- |
| **HTTP Server & Routing** | Starts the Java 17 web server on port `8080`, maps routes, and handles student, teacher, and classroom requests. |
| **Accounts & Auth** | Manages sign-in, sign-up, sessions, role checks, and initial `owner` account creation (`java -jar target/learnforfree-1.0.jar owner`). |
| **Courses, Units & Lessons** | Models courses, units, ordered lessons, and teacher lesson-text import workflows. |
| **Quizzes & Questions** | Manages saved quiz questions, answer keys, student submissions, and grading requests. |
| **Live Polls (`LivePoll`, `ClassQuestion`)** | Checks the active round ID, records `A`/`B`/`C` votes, blocks duplicate votes in the same round, and reveals answers when closed. |
| **`Calculator.java`** | Starts `./target/grade`, sends inputs over standard I/O, and parses outputs for quiz grading, vote counts, progress metrics, and next-page routing. |
| **`Store.java`** | Reads and saves persisted files under `data/`, writing to a temporary file before atomically moving it into the final location. |

---

## Tools and File Structure

Built with **IntelliJ IDEA**, **Java 17**, **C++17**, and **Apache Maven** (`pom.xml`), using **HTML**, **CSS**, and **JavaScript** on the frontend.

```text
LearnForFree/
├── pom.xml                         # Maven build configuration for Java and C++
├── src/main/java/learnforfree/      # HTTP server, accounts, teaching tools, Store.java, polls & Calculator.java
├── src/main/cpp/grade.cpp           # Quiz grading, poll tallies, progress & navigation algorithms
├── src/main/resources/pages/       # Sign-in and sign-up HTML templates
├── src/main/resources/assets/      # CSS stylesheets, JavaScript files, images and fonts
├── images/                         # README screenshots and architecture diagram (readmeim.png, readmeim1.png, architecture.png)
├── data/                           # Local persisted accounts, courses, lessons and student records
└── target/                         # Compiled Java JAR and native C++ binaries
```

---

## C++ Concepts and Algorithms (`src/main/cpp/grade.cpp`)

| Job | How the code does it |
| :--- | :--- |
| **Grade a quiz** | `QuizResult` loops through two strings and compares letters at matching positions, rejecting invalid letters or unequal lengths. |
| **Count votes** | `PollTally` uses three array positions for `A`, `B`, and `C`. Each vote increments its slot; with zero votes, all percentages are zero. |
| **Measure progress** | `CourseProgress` uses a set of finished lesson IDs, a map from unit to course, and a `Count` structure holding finished and total lessons. |
| **Choose the next page** | Finds the current lesson in an ordered vector and returns the next lesson, the unit quiz, or the course page. |

Read-only string parameters use `const` reference (`const std::string&`), `main` reads command-line arguments via `argv`, and C++ exchanges values with Java over standard input and output while `Store.java` manages saved files on disk.

---

## Compile and Run

Install **JDK 17**, **Apache Maven**, and a **C++17 compiler** available as `c++`. From the project folder:

```sh
mvn package
# First installation only: create the owner account
java -jar target/learnforfree-1.0.jar owner
# Start the website and open the address printed in Terminal
java -jar target/learnforfree-1.0.jar
```

### Sample Inputs

| Command | Output | Meaning |
| :--- | :--- | :--- |
| `./target/grade ABC ACC` | `2 66 D` | Two of three answers match (`66%` whole-number score, grade `D`). |
| `./target/grade ABC ABC` | `3 100 A` | All three answers match (`100%`, grade `A`). |

---

## Development Milestones and Contributions

| Milestone | Member | Code responsibility |
| :--- | :--- | :--- |
| **Application foundation** | Saidmuxammadxon Odilov | Maven build, Java request routing and file storage (`Store.java`) |
| **Teacher workflow** | Abdukayumov Asilbek | Course and unit editing, lesson forms and quiz-question forms |
| **Calculation and integration** | Saidmuxammadxon Odilov | Java-to-C++ communication (`Calculator.java`), grading, poll counts and course progress |
| **Website interface** | Abdukayumov Asilbek | Page layouts, form controls and mobile styling |
| **Classroom workflow** | Both members | Connecting saved questions, live voting and results in the website |

---

## Challenges and Solutions

* **Calling C++ from Java:** `Calculator.java` launches `./target/grade` as an external process via `ProcessBuilder`, streams inputs over `stdin`, and parses outputs from `stdout`.
* **Keeping votes in the right round:** `LivePoll` validates the round ID and `ClassQuestion` tracks voters so duplicate votes in the same round are prevented.
* **Protecting saved lessons:** `Store.java` writes to a temporary file first and moves it into the final location so saved data is protected.

---

## Future Improvements and Conclusion

Future goals include expanding cloud hosting and supporting multiple simultaneous classrooms. Right now, **LearnForFree** lets teachers reuse one question for both graded assessment and live classroom feedback while students track progress through their courses.

## Authors

* **Saidmuxammadxon Odilov** — 260474
* **Abdukayumov Asilbek** — 260493
