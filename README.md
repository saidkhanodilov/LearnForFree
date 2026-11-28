# LearnForFree

LearnForFree is a free classroom for any subject. A teacher organizes a course into units, writes lessons, and adds quiz questions. A learner can work through those lessons independently or answer a live question with the class.

## How the classroom works

- **Learners** read lessons, take unit quizzes, and see which answers they missed. The **My learning** page shows their progress in each course.
- **Teachers** create courses and edit their lessons and quizzes. They can also open a quiz question for a live vote.
- **The admin** grants teacher access to registered users.

## Where Java and C++ fit

Java serves the pages, handles sign-in, and saves classroom work in the local `data/` folder. C++ grades quizzes, counts live votes, calculates course progress, and chooses what opens after a lesson.

For example, when a learner finishes the last lesson in a unit, Java asks C++ for the next page. C++ chooses the unit quiz if one exists, or the course outline otherwise. Java then saves the completion and opens that page.

## Run locally

You need JDK 17 or newer, Maven 3.9 or newer, and a C++17 compiler. From the folder containing `pom.xml`, build the project:

```sh
mvn package
```

On the first run, create the admin account and choose a password:

```sh
java -jar target/learnforfree-1.0.jar owner
```

Start the website:

```sh
java -jar target/learnforfree-1.0.jar
```

Open http://localhost:8080 and sign in as `owner`. New installations start with an empty course library.

## Live presentation

1. In the teacher panel, open a unit with a saved quiz question and select **Ask the class**.
2. In a private browser window, sign in as a learner, open **Live question**, and vote.
3. Return to the teacher window to show the vote count and percentages. Select **Close and reveal answer** to show the correct choice.

## Credits

Claude and OpenAI Codex assisted with development. Credits for the original project material and bundled fonts are in [NOTICES.txt](NOTICES.txt).
