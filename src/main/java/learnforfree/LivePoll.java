// LivePoll runs one live classroom question at a time.
// 1. Lets a teacher start a poll using a saved quiz question.
// 2. Shows students the A, B, and C buttons and sends their votes to ClassQuestion.
// 3. Shows how many votes each answer got and its percentage as a bar.
// 4. Lets the teacher who started the poll or an admin close it and reveal the correct answer.
package learnforfree;


import static learnforfree.Web.*;

import learnforfree.Store.Row;

import java.io.IOException;


class LivePoll {
    private ClassQuestion current;
    private final String[] choices = {"A", "B", "C"};

    String start(Web page) throws IOException {
        Row question = page.get("questions", page.value("id"));
        new Studio(page).requireUnitAccess(question.get("parent"));
        if (current != null && current.isOpen()) {
            if (current.teacher.equals(page.user.id())
                    && current.question.id().equals(question.id())) return "/live";
            throw new Problem(
                    409, "A live question is already open. Finish it before starting another.");
        }
        current = new ClassQuestion(question, page.user.id());
        return "/live";
    }

    private boolean host(Web page) {
        return page.admin() || page.teacher() && current.teacher.equals(page.user.id());
    }

    String vote(Web page) throws IOException, InterruptedException {
        if (current == null || !current.round.equals(page.value("round"))) return "/live";
        if (host(page)) throw new Problem(403, "The host presents the question.");
        current.vote(page.user.id(), page.value("choice"));
        return "/live";
    }

    String close(Web page) {
        if (current == null || !current.round.equals(page.value("round"))) return "/live";
        if (!host(page)) throw new Problem(403, "Only the teacher or owner can reveal the answer.");
        current.close();
        return "/live";
    }

    boolean shouldRefresh(Web page) {
        if (page.user == null) return false;
        if (current == null) return true;
        return current.isOpen() && (host(page) || current.hasVoted(page.user.id()));
    }

    String page(Web page) {
        page.signedIn();
        String content;
        if (current == null) {
            content = "<h1>Waiting for a question</h1><p>This page opens the question when the teacher starts it.</p>";
            if (page.teacher()) content += link("/teacher", "Choose a saved quiz question");
        } else {
            content = "<h1>" + safeText(current.question, "prompt") + "</h1>";
            if (current.isOpen() && !host(page) && !current.hasVoted(page.user.id())) {
                content += ballot(page);
            } else {
                content += results(page);
            }
        }
        String html = "<section class='reading paper'><p class='live-label'>Live classroom</p>";
        return page.layout("Live question", html + content + "</section>");
    }

    private String ballot(Web page) {
        String html = page.form("/vote") + hidden("round", current.round);
        for (String letter : choices) {
            html += """
                    <button class="ballot" name="choice" value="%s">%s · %s</button>
                    """.formatted(letter, letter, safeText(current.question, letter));
        }
        return html + "</form>";
    }

    private String results(Web page) {
        String html = chart();
        if (!current.isOpen()) return html + link("/live", "Check for the next question");
        if (host(page)) {
            html += page.form("/close-poll") + hidden("round", current.round)
                    + endForm("Close and reveal answer");
        }
        return html;
    }

    private String chart() {
        String status = current.isOpen() ? "Voting open" : "Voting closed";
        int total = current.total();
        String countLabel = total == 1 ? "1 vote" : total + " votes";
        String html = "<p><strong>" + countLabel + "</strong> · " + status + "</p>";
        for (int i = 0; i < choices.length; i++) {
            String letter = choices[i];
            String answer = escapeHtml(current.question.get(letter));
            int count = current.count(i);
            int percent = current.percent(i);
            html += """
                    <div class="poll-row">
                      <strong>%s · %s</strong>
                      <span>%d (%d%%)</span>
                      <progress aria-label="Option %s" max="100" value="%d"></progress>
                    </div>
                    """.formatted(letter, answer, count, percent, letter, percent);
        }
        if (!current.isOpen()) {
            String answer = current.question.get("correct");
            html +=
                    "<p><strong>Correct answer: "
                            + answer
                            + " · "
                            + escapeHtml(current.question.get(answer))
                            + "</strong></p>";
        }
        return html;
    }
}
