
package learnforfree;

import static learnforfree.Web.*;
import learnforfree.Store.Row;

import java.io.IOException;
import java.util.List;

class Quiz {
    private final Web page;
    private final Store db;

    Quiz(Web page) {
        this.page = page;
        this.db = page.db;
    }

    private String revision(List<Row> questions) {
        StringBuilder version = new StringBuilder();
        for (Row question : questions) {
            version.append(question.id() + "/" + question.get("edited") + ";");
        }
        return version.toString();
    }

    String quiz() throws IOException {
        Row unit = page.get("units", page.value("id"));
        List<Row> questions = db.children("questions", unit.id());
        String back = link("/course?id=" + unit.get("parent"), "Course outline");
        String html = "<section class='paper reading'>" + back + "<h1>Unit quiz</h1>" +
                "<p>"
                + safeText(unit, "title") +
                "</p>";
        if (questions.isEmpty()) {
            html += "<p>Your teacher has not added questions yet.</p>";
        } else if (page.user == null) {
            html += link("/signin", "Sign in to take this quiz");
        } else {
            html += page.form("/submit") + hidden("id", unit.id()) + hidden("revision", revision(questions));
            for (int i = 0; i < questions.size(); i++) {
                html += questionForm(questions.get(i), i + 1);
            }
            html += endForm("Check my answers");
        }
        return page.layout("Unit quiz", html + "</section>");
    }

    private String questionForm(Row question, int number) {
        String html = "<fieldset><legend>" + number + ". " + safeText(question, "prompt") + "</legend>";
        for (String letter : List.of("A", "B", "C")) {
            html += """
                    <label class="choice"><input required type="radio" name="q%s" value="%s">%s</label>
                    """.formatted(question.id(), letter, safeText(question, letter)); // fills %s with answers like A or B or C
        }
        return html + "</fieldset>";
    }

    String submitQuiz() throws IOException, InterruptedException {
        Row unit = page.get("units", page.value("id"));
        List<Row> questions = db.children("questions", unit.id());
        if (questions.isEmpty() || !revision(questions).equals(page.value("revision"))) {
            throw new Problem(409, "The quiz changed. Reopen the unit quiz to see its current questions.");
        }

        Row attempt = new Row(page.user.id() + "_" + unit.id());
        attempt.set("parent", page.user.id());
        attempt.set("unit", unit.id());
        String key = "";
        String answers = "";
        for (int i = 0; i < questions.size(); i++) {
            Row question = questions.get(i);
            String choice = page.value("q" + question.id());
            if (!choice.matches("[ABC]")) {
                throw new IllegalArgumentException("Choose one answer for each question.");
            }
            String correct = question.get("correct");
            key += correct;
            answers += choice;

            // Snapshot exact question and answer wording into the attempt record
            attempt.set("prompt" + i, question.get("prompt"));
            attempt.set("chosen" + i, question.get(choice));
            attempt.set("expected" + i, question.get(correct));
        }
        Calculator.Grade grade = Calculator.grade(key, answers);
        attempt.set("correct", Integer.toString(grade.correct));
        attempt.set("percent", Integer.toString(grade.percent));
        attempt.set("grade", grade.letter);
        attempt.set("key", key);
        attempt.set("answers", answers);
        db.save("results", attempt);
        return "/result?id=" + unit.id();
    }

    // Builds upper score summary HTML (percentage, letter grade, and progress bar)
    private String scoreHeader(Row unit, Row attempt) {
        int total = attempt.get("key").length();
        int percent = Integer.parseInt(attempt.get("percent"));
        return """
                <section class="paper reading"><span class="eyebrow">Quiz result</span><h1>%s</h1>
                  <div class="score"><div><b>%d%%</b><p>%s of %d correct · Grade %s</p></div>
                    <progress aria-label="Quiz score" max="100" value="%d"></progress>
                  </div>
                  <h2>How your score was calculated</h2>
                  <p>Compare your choice (left) with the answer key (right). Each match earns one point.</p>
                """.formatted(safeText(unit, "title"), percent, safeText(attempt, "correct"), total,
                        safeText(attempt, "grade"), percent);
    }

    // Build green (1 pt) or red (0 pt) result box for one question
    private String pointTile(int number, char chosen, char expected) {
        String heading = "<small>Question " + number + "</small>";
        if (chosen == expected) {
            return "<div class='match yes'>" + heading + "<b>" + chosen + " = " + expected + "</b>1 point</div>";
        }
        return "<div class='match no'>" + heading + "<b>" + chosen + " ≠ " + expected + "</b>0 points</div>";
    }

    private String answerReview(Row attempt, int index, boolean correct) {
        String label = correct ? "Correct" : "Review";
        String html = """
                <section class="review"><small>%s</small><h3>%s</h3><p>Your answer: %s</p>
                """.formatted(label, safeText(attempt, "prompt" + index), safeText(attempt, "chosen" + index));
        if (!correct) {
            html += "<p>Correct answer: " + safeText(attempt, "expected" + index) + "</p>";
        }
        return html + "</section>";
    }

    String result() throws IOException {
        page.signedIn();
        Row unit = page.get("units", page.value("id"));
        Row attempt = page.get("results", page.user.id() + "_" + unit.id());
        String key = attempt.get("key");
        String answers = attempt.get("answers");
        String tiles = "";
        String review = "";
        for (int i = 0; i < key.length(); i++) {
            char chosen = answers.charAt(i);
            char expected = key.charAt(i);
            tiles += pointTile(i + 1, chosen, expected);
            review += answerReview(attempt, i, chosen == expected);
        }

        String html = scoreHeader(unit, attempt)
                + "<div class='row'>" + tiles + "</div>";
        html    += "<p>" + safeText(attempt, "correct") + " × 100 ÷ "
                + key.length()
                + " = "
                + safeText(attempt, "percent")
                + "% after rounding down</p><h2>Answer review</h2>"
                + review;
        html    += link("/course?id=" + unit.get("parent"), "Course outline") + " · "
                + link("/quiz?id=" + unit.id(), "Retake quiz");
        return page.layout("Quiz result", html + "</section>");
    }
}
