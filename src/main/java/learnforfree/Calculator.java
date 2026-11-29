// This class connects Java to our C++ program target/grade
// 1. grade() sends the answer key and learner's answer.
// 2. tally() sends the class votes. It reads back a count and percents for A, B, C.
// 3. progress() sends units, lessons and completed lesson IDs.
// 4. nextPage() sends the current lesson and the unit's lesson order.
// 5.run() to start C++ and send input and read its output and also check its exit code(0, success) or (1, failure)
package learnforfree;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

import learnforfree.Store.Row;

class Calculator {
    static class Grade {
        final int correct;
        final int percent;
        final String letter;

        Grade(int correct, int percent, String letter) {
            this.correct = correct;
            this.percent = percent;
            this.letter = letter;
        }
    }

    static class Tally {
        final int[] counts = new int[3];
        final int[] percentages = new int[3];
    }

    static Grade grade(String answerKey, String answers) throws IOException, InterruptedException {
        ProcessBuilder command = new ProcessBuilder("target/grade", answerKey, answers);
        String result = run(command, "");
        try (Scanner numbers = new Scanner(result)) {
            return new Grade(numbers.nextInt(), numbers.nextInt(), numbers.next());
        }
    }

    static Tally tally(String votes) throws IOException, InterruptedException {
        ProcessBuilder command = new ProcessBuilder("target/grade", "--poll");
        String result = run(command, votes);
        Tally tally = new Tally();
        try (Scanner numbers = new Scanner(result)) {
            for (int i = 0; i < 3; i++) {
                tally.counts[i] = numbers.nextInt();
                tally.percentages[i] = numbers.nextInt();
            }
        }
        return tally;
    }

    static class LessonCount {
        final int finished;
        final int total;

         LessonCount(int finished, int total) {
            this.finished = finished;
            this.total = total;
        }
    }

    static Map<String, LessonCount> progress(Store db, String learner) throws IOException, InterruptedException {
        StringBuilder input = new StringBuilder();
        for (Row done : db.children("done", learner)) {
            input.append("done " + done.get("lesson") + "\n");
        }
        for (Row unit : db.list("units")) {
            input.append("unit " + unit.id() + " " + unit.get("parent") + "\n");
        }
        for (Row lesson : db.list("lessons")) {
            input.append("lesson " + lesson.id() + " " + lesson.get("parent") + "\n");
        }

        String result = run(
                new ProcessBuilder("target/grade", "--progress"),
                input.toString()
        );
        Map<String, LessonCount> courses = new HashMap<>();
        try (Scanner rows = new Scanner(result)) {
            while (rows.hasNext()) {
                String course = rows.next();
                int finished = rows.nextInt();
                int total = rows.nextInt();
                courses.put(course, new LessonCount(finished, total));
            }
        }
        return courses;
    }

    static String nextPage(Store db, Row unit, String currentLesson) throws IOException, InterruptedException {
        StringBuilder lessonIds = new StringBuilder();
        for (Row lesson : db.children("lessons", unit.id())) {
            lessonIds.append(lesson.id()).append('\n');
        }
        boolean hasQuiz = !db.children("questions", unit.id()).isEmpty();
        ProcessBuilder command = new ProcessBuilder("target/grade", "--next", currentLesson,
                unit.id(), unit.get("parent"), Boolean.toString(hasQuiz));
        return run(command, lessonIds.toString()).strip();
    }

    private static String run(ProcessBuilder command, String input) throws IOException, InterruptedException {
        Process program = command.start();
        // sends to c++
        try (BufferedWriter writer = program.outputWriter(StandardCharsets.UTF_8)) { // UTF_8 is rule of converting between text to bytes
            writer.write(input);
        }
        String result;
        // sends back to java
        try (InputStream output = program.getInputStream()) {
            result = new String(output.readAllBytes(), StandardCharsets.UTF_8);
        }
        if (program.waitFor() != 0) {
            throw new IOException("The C++ calculator could not finish.");
        }
        return result;
    }
}
