// Studio runs the teacher and admin panels.
// 1. Lets teachers create courses and add units to them.
// 2. Checks who can edit each course and its units.
// 3. Lets teachers add and edit lessons and quiz questions inside a unit.
// 4. Lets teachers pick a saved question to ask the class live.
// 5. Lets the admin give or remove teacher access.
package learnforfree;

import static learnforfree.Web.*;

import learnforfree.Store.Row;

import java.io.IOException;
import java.net.URI;
import java.util.*;

class Studio {
    private final Web page;
    private final Store db;

    Studio(Web web) {
        page = web;
        db = web.db;
    }

    private void requireTeacher() {

        if (!page.teacher()) throw new Problem(403, "A teacher account is required.");
    }

    private boolean owns(Row course) {
        return page.admin() || course.get("owner").equals(page.user.id());
    }
    private Row ownedCourse(String id) throws IOException {
        requireTeacher();
        Row course = page.get("courses", id);
        if (!owns(course)) throw new Problem(403, "This course belongs to another teacher.");
        return course;
    }

    Row requireUnitAccess(String id) throws IOException {
        Row unit = page.get("units", id);
        ownedCourse(unit.get("parent"));
        return unit;
    }

    private String newId() {
        return UUID.randomUUID().toString();
    }

    String panel() throws IOException {
        requireTeacher();
        String html =
                "<section class='inner'><h1>Teacher panel</h1><section class='unit'><h2>New course</h2>"
                        + page.form("/new-course")
                        + input("Course title", "title", 90)
                        + endForm("Create course")
                        + "</section>";
        for (Row course : db.list("courses")) {
            if (!owns(course)) continue;
            html += "<section class='unit' id='course-%s'><h2>%s</h2>"
                    .formatted(course.id(), safeText(course, "title"));
            html += link("/course?id=" + course.id(), "View course") + "<ul class='rows'>";
            for (Row unit : db.children("units", course.id())) {
                html += "<li>" + link("/edit?id=" + unit.id(), unit.get("title")) + "</li>";
            }
            html +=
                    "</ul>"
                            + page.form("/new-unit")
                            + hidden("id", course.id())
                            + input("New unit title", "title", 90)
                            + endForm("Add unit")
                            + "</section>";
        }
        return page.layout("Teacher panel", html + "</section>");
    }

    String createCourse() throws IOException {
        requireTeacher();
        Row course = new Row(newId());
        course.set("title", page.required("title", 90));
        course.set("owner", page.user.id());
        db.save("courses", course);
        return "/teacher#course-" + course.id();
    }

    String createUnit() throws IOException {
        Row course = ownedCourse(page.value("id"));
        Row unit = new Row(newId());
        unit.set("parent", course.id());
        unit.set("title", page.required("title", 90));
        db.save("units", unit);
        return "/edit?id=" + unit.id();
    }

    private Row item(String table, Row unit, String id) throws IOException {
        if (id.isBlank()) {
            Row newItem = new Row(newId());
            newItem.set("parent", unit.id());
            return newItem;
        }
        Row row = page.get(table, id);
        if (!row.get("parent").equals(unit.id()))
            throw new Problem(403, "This item belongs to another unit.");
        return row;
    }

    private String field(String label, String key, String value, int limit) {
        return "<label>%s<input required name='%s' maxlength='%d' value='%s'></label>"
                .formatted(escapeHtml(label), key, limit, escapeHtml(value));
    }

    private String lessonForm(Row unit, Row lesson) {
        return page.form("/save-lesson")
                + hidden("id", unit.id())
                + hidden("item", page.value("lesson"))
                + field("Lesson title", "title", lesson.get("title"), 100)
                + """
                  <label>Lesson text<textarea id="body" name="body" maxlength="30000" required rows="6">%s</textarea></label>
                  <details class="extras"><summary>Import text, add an example or link a video</summary>
                    <label>Import a .txt file<input disabled id="import" type="file" accept=".txt,text/plain"></label>
                    <small id="import-note" role="status"></small>
                    <label>Worked example or quotation<textarea name="code" maxlength="8000" rows="3">%s</textarea></label>
                    <label>YouTube link<input name="video" type="url" maxlength="500" value="%s"></label>
                  </details>
                  """
                        .formatted(
                                escapeHtml(lesson.get("body")),
                                escapeHtml(lesson.get("code")),
                                escapeHtml(lesson.get("video")))
                + endForm("Save lesson");
    }

    private String questionForm(Row unit, Row question) {
        String html =
                page.form("/save-question")
                        + hidden("id", unit.id())
                        + hidden("item", page.value("question"))
                        + field("Question", "prompt", question.get("prompt"), 350)
                        + "<fieldset><legend>Answers</legend><p>Mark the correct choice.</p>";
        for (String letter : List.of("A", "B", "C")) {
            String checked = letter.equals(question.get("correct")) ? " checked" : "";
            html += """
                    <div class="option-row">
                      <label class="answer-key">
                        <input required type="radio" name="correct" value="%s"%s aria-label="Mark %s correct">%s
                      </label>
                      <input required name="%s" aria-label="Option %s" maxlength="200" value="%s">
                    </div>
                    """.formatted(letter, checked, letter, letter, letter, letter, safeText(question, letter));
        }
        return html + "</fieldset>" + endForm("Save question");
    }

    String editor() throws IOException {
        Row unit = requireUnitAccess(page.value("id"));
        String url = "/edit?id=" + unit.id();
        boolean quiz = page.value("tab").equals("quiz") || !page.value("question").isBlank();
        String back = link("/teacher#course-" + unit.get("parent"), "Teacher panel");
        String tabs = tab(url, "Lessons", !quiz) + tab(url + "&tab=quiz", "Unit quiz", quiz);
        String html = """
                <section class="inner">%s<h1>%s</h1>
                  <nav class="row tabs" aria-label="Unit editor">%s</nav>
                """.formatted(back, safeText(unit, "title"), tabs);
        if (quiz) {
            html += questionEditor(unit, url);
        } else {
            html += lessonEditor(unit, url);
        }
        return page.layout("Edit unit", html + "</section>");
    }

    private String lessonEditor(Row unit, String url) throws IOException {
        String id = page.value("lesson");
        Row lesson = item("lessons", unit, id);
        String title = id.isEmpty() ? "Add lesson" : "Edit lesson";
        String html = editorPanel(title, "Lesson saved.", lessonForm(unit, lesson));
        if (!id.isEmpty()) html += link(url, "Add another lesson");

        List<Row> lessons = db.children("lessons", unit.id());
        if (!lessons.isEmpty()) {
            html += "<h2>Saved lessons</h2><ol class='edit-list'>";
            for (Row saved : lessons) {
                html += "<li>" + link(url + "&lesson=" + saved.id(), saved.get("title")) + "</li>";
            }
            html += "</ol>";
        }
        return html;
    }

    private String questionEditor(Row unit, String url) throws IOException {
        String id = page.value("question");
        Row question = item("questions", unit, id);
        String title = id.isEmpty() ? "Add question" : "Edit question";
        String html = editorPanel(title, "Question saved.", questionForm(unit, question));
        if (!id.isEmpty()) html += link(url + "&tab=quiz", "Add another question");

        List<Row> questions = db.children("questions", unit.id());
        if (!questions.isEmpty()) {
            html += "<h2>Saved questions</h2><ol class='edit-list'>";
            for (Row saved : questions) {
                html += "<li>" + link(url + "&question=" + saved.id(), saved.get("prompt"));
                html +=
                        page.form("/start-poll")
                                + hidden("id", saved.id())
                                + endForm("Ask the class")
                                + "</li>";
            }
            html += "</ol>";
        }
        return html;
    }

    private String editorPanel(String title, String message, String form) {
        String html = "<section class='unit editor'><h2>" + title + "</h2>";
        if (page.value("saved").equals("1")) html += "<p role='status'>" + message + "</p>";
        return html + form + "</section>";
    }

    private String tab(String url, String label, boolean active) {
        String state = active ? " aria-current='page'" : "";
        return "<a href='" + escapeHtml(url) + "'" + state + ">" + label + "</a>";
    }

    private boolean isYouTubeLink(String video) {
        if (video.length() > 500) return false;
        URI uri = URI.create(video);
        if (!"https".equalsIgnoreCase(uri.getScheme())) return false;
        if (uri.getHost() == null || uri.getUserInfo() != null) return false;
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        return List.of("youtu.be", "www.youtube.com", "youtube.com").contains(host);
    }

    String saveLesson() throws IOException {
        Row unit = requireUnitAccess(page.value("id"));
        Row row = item("lessons", unit, page.value("item"));
        String video = page.value("video").strip();
        if (!video.isEmpty() && !isYouTubeLink(video)) {
            throw new IllegalArgumentException("Use an HTTPS YouTube link.");
        }
        if (page.value("code").length() > 8000)
            throw new IllegalArgumentException("Keep the example under 8,001 characters.");
        row.set("title", page.required("title", 100));
        row.set("body", page.required("body", 30000));
        row.set("code", page.value("code"));
        row.set("video", video);
        db.save("lessons", row);
        return "/edit?id=" + unit.id() + "&saved=1";
    }

    String saveQuestion() throws IOException {
        Row unit = requireUnitAccess(page.value("id"));
        Row q = item("questions", unit, page.value("item"));
        q.set("prompt", page.required("prompt", 350));
        for (String letter : List.of("A", "B", "C")) q.set(letter, page.required(letter, 200));
        String correct = page.value("correct");
        if (!correct.matches("[ABC]")) throw new IllegalArgumentException("Select A, B or C.");
        q.set("correct", correct);
        q.set("edited", newId());
        db.save("questions", q);
        return "/edit?id=" + unit.id() + "&tab=quiz&saved=1"; // Redirect back to the unit's quiz tab with a success flag
    }

    String adminPanel() throws IOException {
        if (!page.admin()) throw new Problem(403, "Owner access is required.");
        String html =
                "<section class='inner'><h1>Admin panel</h1><p>Give a registered learner teacher access so they can publish their own courses.</p>"
                        + "<section class='unit'><h2>Accounts</h2><ul class='rows'>";
        for (Row person : db.list("users")) {
            String role = person.get("role");
            html += "<li><div><strong>%s</strong><small>%s</small></div>"
                    .formatted(escapeHtml(person.id()), escapeHtml(role));
            if (!role.equals("admin")) {
                boolean teacher = role.equals("teacher");
                html +=
                        page.form("/role")
                                + hidden("id", person.id())
                                + hidden("role", teacher ? "learner" : "teacher")
                                + endForm(teacher ? "Remove teacher access" : "Make teacher");
            }
            html += "</li>";
        }
        return page.layout(
                "Admin panel",
                html
                        + "</ul></section>"
                        + link("/teacher", "Manage course content")
                        + "</section>");
    }

    String setRole() throws IOException {
        if (!page.admin()) throw new Problem(403, "Owner access is required.");
        Row person = page.get("users", page.value("id"));
        String role = page.value("role");
        if (person.get("role").equals("admin") || !Set.of("learner", "teacher").contains(role))
            throw new Problem(403, "This role change is unavailable.");
        person.set("role", role);
        db.save("users", person);
        return "/admin";
    }
}
