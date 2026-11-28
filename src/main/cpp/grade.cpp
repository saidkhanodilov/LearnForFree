#include <iostream>
#include <map>
#include <set>
#include <stdexcept>
#include <string>
#include <vector>

using namespace std;

bool isChoice(char letter) {
    return letter == 'A' || letter == 'B' || letter == 'C';
}

class QuizResult {
private:
    int correct;
    int total;

public:
    QuizResult(const string& key, const string& answers) {
        correct = 0;
        if (key.empty()) {
            throw invalid_argument("A quiz needs at least one question.");
        }
        if (key.size() != answers.size()) {
            throw invalid_argument("Give exactly one answer per question.");
        }

        total = static_cast<int>(key.size());
        for (int position = 0; position < total; position++) {
            char expected = key[position];
            char chosen = answers[position];
            if (!isChoice(expected) || !isChoice(chosen)) {
                throw invalid_argument("Use only A, B or C.");
            }
            if (chosen == expected) {
                correct++;
            }
        }
    }

    int correctCount() const {
        return correct;
    }

    int percent() const {
        return correct * 100 / total;
    }

    char letterGrade() const {
        int score = percent();
        if (score >= 90) {
            return 'A';
        }
        if (score >= 80) {
            return 'B';
        }
        if (score >= 70) {
            return 'C';
        }
        if (score >= 60) {
            return 'D';
        }
        return 'F';
    }
};

// One object counts the class votes. The three slots correspond to A, B and C.
class PollTally {
private:
    int counts[3] = {0, 0, 0};
    int total = 0;

public:
    void add(char choice) {
        switch (choice) {
            case 'A':
                counts[0]++;
                break;
            case 'B':
                counts[1]++;
                break;
            case 'C':
                counts[2]++;
                break;
            default:
                throw invalid_argument("Unknown poll choice.");
        }
        total++;
    }

    int count(int position) const {
        return counts[position];
    }

    int percent(int position) const {
        if (total == 0) {
            return 0;
        }
        return count(position) * 100 / total;
    }
};

void printQuizResult(const string& key, const string& answers) {
    QuizResult quiz(key, answers);
    cout << quiz.correctCount() << ' ' << quiz.percent() << ' ' << quiz.letterGrade() << '\n';
}

void printPollResult() {
    string votes;
    getline(cin, votes);

    PollTally poll;
    for (char vote : votes) {
        poll.add(vote);
    }
    for (int position = 0; position < 3; position++) {
        cout << poll.count(position) << ' ' << poll.percent(position) << '\n';
    }
}

// A learner's progress across all courses. Only lesson IDs count as completed work.
class CourseProgress {
private:
    struct Count {
        int finished = 0;
        int total = 0;
    };

    set<string> finishedLessons;
    map<string, string> courseOfUnit;
    map<string, Count> courseCounts;

public:
    void markFinished(const string& lesson) {
        finishedLessons.insert(lesson);
    }

    void addUnit(const string& unit, const string& course) {
        courseOfUnit[unit] = course;
    }

    void addLesson(const string& lesson, const string& unit) {
        const string& course = courseOfUnit.at(unit);
        courseCounts[course].total++;
        if (finishedLessons.count(lesson) == 1) {
            courseCounts[course].finished++;
        }
    }

    void print() const {
        for (const auto& [course, count] : courseCounts) {
            cout << course << ' ' << count.finished << ' ' << count.total << '\n';
        }
    }
};

void printCourseProgress() {
    CourseProgress progress;
    string type, id, parent;
    // Java sends this learner's completions first, then units, then lessons.
    while (cin >> type) {
        if (!(cin >> id)) {
            throw invalid_argument("Missing entry ID.");
        }
        if (type == "done") {
            progress.markFinished(id);
            continue;
        }
        if (!(cin >> parent)) {
            throw invalid_argument("Missing parent ID.");
        }
        if (type == "unit") {
            progress.addUnit(id, parent);
        } else if (type == "lesson") {
            progress.addLesson(id, parent);
        } else {
            throw invalid_argument("Unknown course entry.");
        }
    }
    progress.print();
}

void printNextPage(const string& current, const string& unit, const string& course, bool hasQuiz) {
    vector<string> lessons;
    string id;
    while (cin >> id) {
        lessons.push_back(id);
    }

    // The last lesson leads to the quiz if this unit has one.
    for (size_t i = 0; i < lessons.size(); i++) {
        if (lessons[i] == current) {
            if (i + 1 < lessons.size()) {
                cout << "/lesson?id=" << lessons[i + 1] << '\n';
            } else if (hasQuiz) {
                cout << "/quiz?id=" << unit << '\n';
            } else {
                cout << "/course?id=" << course << '\n';
            }
            return;
        }
    }
    throw invalid_argument("This lesson is missing from its unit.");
}

int main(int argc, char* argv[]) {
    try {
        if (argc == 2 && string(argv[1]) == "--poll") {
            printPollResult();
        } else if (argc == 2 && string(argv[1]) == "--progress") {
            printCourseProgress();
        } else if (argc == 6 && string(argv[1]) == "--next") {
            printNextPage(argv[2], argv[3], argv[4], string(argv[5]) == "true");
        } else if (argc == 3) {
            printQuizResult(argv[1], argv[2]);
        } else {
            cerr << "Choose quiz answers, --poll, --progress or --next.\n";
            return 1;
        }
    } catch (const exception& error) {
        cerr << error.what() << '\n';
        return 1;
    }
    return 0;
}
