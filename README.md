# LearnForFree

An empty classroom for any subject. Teachers add courses, units, lessons and quiz questions. Learners save progress and see how their answers were graded.

## Run

Use JDK 17+, Maven 3.9+ and a C++17 compiler. In the folder containing pom.xml:

```sh
mvn package
java -jar target/learnforfree-1.0.jar owner
java -jar target/learnforfree-1.0.jar
```

The middle command creates your admin account once, in a terminal with the server stopped. Open **http://localhost:8080** and sign in as **owner**. On later starts use the last command. Grant teacher access in Admin panel.

## Try the live question

1. In **Teacher panel**, create a course, unit, and quiz question. Select **Ask the class** beside the saved question.
2. Sign in as a learner in a private browser window. Open **Live question** and tap an answer.
3. Watch the teacher’s chart update, then choose **Close and reveal answer**. Each learner gets one vote. The class shares one active question at a time. Starting the next round or restarting the server clears that activity. Regular quiz results and lessons are saved on disk.

To use separate devices on a trusted classroom LAN, run `java -Dlff.bind=0.0.0.0 -jar target/learnforfree-1.0.jar` and open the laptop’s LAN address on port 8080. The default address is local to one laptop.

Java handles pages, accounts and saved classroom work. C++ grades quizzes, tallies live votes, counts completed lessons per course and chooses where a learner goes after finishing a lesson. The project uses the Java and C++ standard libraries.

## Credits

The supplied project provided the LearnForFree concept, original logo and grade cutoffs. Notices for the original material and bundled fonts are in NOTICES.txt. OpenAI Codex assisted with the application and artwork. Acknowledge the assistance your team used in the report, including earlier Claude assistance where applicable.
