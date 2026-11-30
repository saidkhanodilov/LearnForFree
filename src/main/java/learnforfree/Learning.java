// Learning.java does 6 jobs:
// 1. Shows the home page and the list of courses.
// 2. Lets learners search for a course.
// 3. Shows a course's units, lessons, and quiz links.
// 4. Opens a lesson so the learner can read it.
// 5. Saves a lesson as finished and sends the learner to the next page.
// 6. Shows how many lessons the learner has finished and their quiz scores.
package learnforfree;

import static learnforfree.Web.*;
import learnforfree.Store.Row;
import learnforfree.Calculator.LessonCount;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;

class Learning {
    private final Web page;
    private final Store db;

    Learning(Web page) {
        this.page = page;
        this.db = page.db;
    }

    String home() throws IOException {
        String action = "<a class='button' href='/signup'>Create an account</a>";
        if (page.user != null) {
            action = "<a class='button' href='/progress'>My learning</a>";
        }
        String hero = """
                <section class="row feature">
                  <div class="intro">
                    <h1>The open<br><em>classroom.</em></h1>
                    <p>Free lessons for every subject. Study at your own pace, or join your class
                    to answer a question together.</p>
                    <div class="row">%s <a href="/library">Browse courses</a></div>
                  </div>
                  <img class="book" src="/assets/open-book.webp" alt="" width="920" height="790">
                </section>
                """.formatted(action);
        String catalog = "<section class='catalog'><h2>Course library</h2>" + cards("") + "</section>";
        return page.layout("Home", hero + catalog);
    }

    String library() throws IOException {
        String query = page.value("q").strip();
        String html = """
                <section class="section inner"><div class="row spread"><h1>Course library</h1>
                  <form class="search" action="/library">
                    <input aria-label="Find a course" name="q" placeholder="Find a course" value="%s">
                    <button>Search</button>
                  </form>
                </div>%s</section>
                """.formatted(escapeHtml(query), cards(query));
        return page.layout("Library", html);
    }

    private String cover(Row course) {
        String title = course.get("title");
        String initial = "•";
        if (!title.isEmpty()) {
            initial = title.substring(0, title.offsetByCodePoints(0, 1));
        }
        return "<div aria-hidden='true' class='cover'>" + escapeHtml(initial) + "</div>";
    }

    private String cards(String query) throws IOException {
        StringBuilder cards = new StringBuilder();
        String search = query.toLowerCase(Locale.ROOT);
        for (Row course : db.list("courses")) {
            String text = course.get("title") + " " + course.get("topic") + " " + course.get("description");
            if (text.toLowerCase(Locale.ROOT).contains(search)) {
                cards.append(courseCard(course));
            }
        }
        if (!cards.isEmpty()) {
            return "<div class='cards'>" + cards + "</div>";
        }
        if (query.isBlank()) {
            String action = page.teacher() ? link("/teacher", "Create a course") : "";
            return "<div class='empty'><p>No courses have been added yet.</p>" + action + "</div>";
        }
        return "<p>No courses matched your search. " + link("/library", "Show all courses") + "</p>";
    }

    private String courseCard(Row course) throws IOException { // created clicable summary of the course
        int count = db.children("units", course.id()).size();
        String length = count == 1 ? "1 unit" : count + " units";
        return """
                <a class="row card" href="/course?id=%s">
                  %s
                  <div class="card-copy"><small>%s</small><h3>%s</h3><p>%s</p></div>
                  <span class="meta">%s</span>
                </a>
                """.formatted(course.id(), cover(course), safeText(course, "topic"),
                        safeText(course, "title"), safeText(course, "description"), length);
    }

    private boolean isComplete(Row lesson) throws IOException {
        if (page.user == null) return false;
        String id = page.user.id() + "_" + lesson.id();
        return db.find("done", id) != null; // ture or false
    }

    private String unitPath(Row unit) throws IOException {
        String html = "<section class='unit'><h3>" + safeText(unit, "title") + "</h3><ol class='path'>";
        for (Row lesson : db.children("lessons", unit.id())) {
            html += "<li>" + link("/lesson?id=" + lesson.id(), lesson.get("title"));
            if (isComplete(lesson)) html += "<small>Completed</small>";
            html += "</li>";
        }
        if (!db.children("questions", unit.id()).isEmpty()) {
            html += "<li class='quiz-node'>" + link("/quiz?id=" + unit.id(), "Unit quiz") + "</li>";
        }
        return html + "</ol></section>";
    }

    String course() throws IOException {
        Row course = page.get("courses", page.value("id"));
        String html = """
                <section class="inner"><a href="/library">Course library</a>
                  <div class="course-head">%s<div><span class="eyebrow">%s</span>
                    <h1>%s</h1><p>%s</p>
                  </div></div>
                """.formatted(cover(course), safeText(course, "topic"), safeText(course, "title"),
                        safeText(course, "description"));
        List<Row> units = db.children("units", course.id());
        if (units.isEmpty()) html += "<p>The first unit is being prepared.</p>";
        for (Row unit : units) html += unitPath(unit);
        return page.layout(course.get("title"), html + "</section>");
    }

    private String lessonBody(Row lesson) throws IOException {
        String html = """
                <article class="paper"><span class="eyebrow">Lesson</span>
                  <h1>%s</h1><div class="prose">%s</div>
                """.formatted(safeText(lesson, "title"), safeText(lesson, "body"));
        if (!lesson.get("code").isBlank()) {
            html += "<blockquote class='example'>" + safeText(lesson, "code") + "</blockquote>";
        }
        if (!lesson.get("video").isBlank()) {
            String video = link(lesson.get("video"), "Watch companion video on YouTube");
            html += "<p class='video'>" + video + "</p>";
        }
        if (page.user == null) {
            html += link("/signin", "Sign in to save your progress");
        } else {
            String label = isComplete(lesson) ? "Continue" : "Mark complete and continue";
            html += page.form("/complete") + hidden("id", lesson.id()) + endForm(label);
        }
        return html + "</article>";
    }

    String lesson() throws IOException {
        Row lesson = page.get("lessons", page.value("id"));
        Row unit = page.get("units", lesson.get("parent"));
        Row course = page.get("courses", unit.get("parent"));
        String outline = cover(course) + unitPath(unit);
        String back = link("/course?id=" + course.id(), course.get("title"));
        String html = """
                <section class="inner">%s<div class="row reader">
                  <aside class="outline">%s</aside>%s
                </div></section>
                """.formatted(back, outline, lessonBody(lesson));
        return page.layout(lesson.get("title"), html);
    }

    String complete() throws IOException, InterruptedException {
        Row lesson = page.get("lessons", page.value("id"));
        Row unit = page.get("units", lesson.get("parent"));
        String next = Calculator.nextPage(db, unit, lesson.id());

        Row completion = new Row(page.user.id() + "_" + lesson.id());
        completion.set("parent", page.user.id());
        completion.set("lesson", lesson.id());
        db.save("done", completion);
        return next;
    }

    String progress() throws IOException, InterruptedException {
        page.signedIn();
        String html = "<section class='inner'><span class='eyebrow'>" + escapeHtml(page.user.id())
                + "</span><h1>My learning</h1>";
        List<Row> courses = db.list("courses");
        if (courses.isEmpty()) {
            html += "<p>Course progress will appear here after your first lesson.</p>";
        } else {
            Map<String, LessonCount> counts = Calculator.progress(db, page.user.id());
            for (Row course : courses) {
                LessonCount count = counts.getOrDefault(course.id(), new LessonCount(0, 0));
                html += progressCard(course, count);
            }
        }
        return page.layout("My learning", html + "</section>");
    }

    private String progressCard(Row course, LessonCount count) throws IOException {
        String title = link("/course?id=" + course.id(), course.get("title"));
        String html = """
                <section class="unit"><h2>%s</h2><p>%d of %d lessons complete</p>
                  <progress aria-label="Lessons complete" max="%d" value="%d"></progress>
                """.formatted(title, count.finished, count.total, Math.max(1, count.total), count.finished);
        for (Row unit : db.children("units", course.id())) {
            Row score = db.find("results", page.user.id() + "_" + unit.id());
            if (score != null) {
                String label = unit.get("title") + " quiz · " + score.get("percent") + "%";
                html += "<p>" + link("/result?id=" + unit.id(), label) + "</p>";
            }
        }
        return html + "</section>";
    }
}
