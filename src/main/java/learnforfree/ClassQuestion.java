// Live poll in memory: 3 jobs
//     1. Hold current question and open/closed status
//     2. Stop same student from voting twice
//     3. Count A, B, C votes and percentages using Calculator

package learnforfree;

import learnforfree.Store.Row;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

class ClassQuestion {
    final Row question;
    final String teacher;
    final String round = UUID.randomUUID().toString();
    private final Map<String, String> votes = new HashMap<>();
    private Calculator.Tally tally = new Calculator.Tally();
    private boolean open = true;

    ClassQuestion(Row question, String teacher) {
        this.question = question;
        this.teacher = teacher;
    }

    boolean isOpen() {
        return open;
    }

    void close() {
        open = false;
    }

    int total() {
        return votes.size();
    }

    int count(int index) {
        return tally.counts[index];
    }

    int percent(int index) {
        return tally.percentages[index];
    }

    boolean hasVoted(String name) {
        return votes.containsKey(name);
    }

    void vote(String name, String answer) throws IOException, InterruptedException {
        if (!open || votes.containsKey(name)) return;
        if (!answer.matches("[ABC]")) throw new IllegalArgumentException("Choose A, B or C.");

        String choices = String.join("", votes.values()) + answer;
        tally = Calculator.tally(choices);
        votes.put(name, answer);
    }
}
