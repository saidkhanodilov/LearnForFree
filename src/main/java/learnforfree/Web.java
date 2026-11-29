// This programm does 5 jobs:
// 1. Checks who is signed in.
// 2. Reads what they typed in a form.
// 3. Finds a saved item, like a lesson.
// 4. Makes links, buttons, and forms.
// 5. Adds the menu and footer to each page.
package learnforfree;

import java.io.IOException;
import java.util.Map;

class Web {
    final Store db;
    final Accounts.Session session;
    final Store.Row user;
    final Map<String, String> fields;

    Web(Store db, Accounts.Session session, Map<String, String> fields) throws IOException {
        this.db = db;
        this.session = session;
        this.fields = fields;
        this.user = session.name.isEmpty() ? null : db.find("users", session.name);
    }

    String value(String key) {

        return fields.getOrDefault(key, "");
    }

    String required(String key, int limit) {
        String value = value(key).strip();
        if (value.isEmpty() || value.length() > limit)
            throw new IllegalArgumentException(
                    "Check the " + key + " field (1–" + limit + " characters).");
        return value;
    }

    static String escapeHtml(String text) {
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    static String safeText(Store.Row row, String field) {

        return escapeHtml(row.get(field));
    }

    static String link(String url, String text) {
        return "<a href='" + escapeHtml(url) + "'>" + escapeHtml(text) + "</a>";
    }

    static String hidden(String key, String value) {
        return "<input type='hidden' name='%s' value='%s'>".formatted(escapeHtml(key), escapeHtml(value)); // %s means space filled with text
    }

    String form(String action) {
        return "<form method='post' action='" + action + "'>" + hidden("token", session.formKey);
    }

    static String input(String label, String name, int limit) {
        return "<label>%s<input required name='%s' maxlength='%d'></label>"
                .formatted(escapeHtml(label), escapeHtml(name), limit);
    }

    static String endForm(String label) {
        return "<button>" + escapeHtml(label) + "</button></form>";
    }

    static class Problem extends RuntimeException {
        final int status;

        Problem(int status, String text) {
            super(text);
            this.status = status;
        }
    }

    Store.Row get(String table, String id) throws IOException {
        Store.Row row = db.find(table, id);
        if (row == null) throw new Problem(404, "This page could not be found.");
        return row;
    }

    boolean admin() {
        return user != null && user.get("role").equals("admin");
    }

    boolean teacher() {
        return admin() || user != null && user.get("role").equals("teacher");
    }

    void signedIn() {
        if (user == null) throw new Problem(401, "Sign in to save your work.");
    }

    String layout(String title, String body) {
        String nav = link("/library", "Library");
        if (user == null)
            nav += link("/signin", "Sign in") + "<a class='button' href='/signup'>Sign up</a>";
        else {
            nav += link("/progress", "My learning");
            nav += link("/live", "Live question");
            if (teacher()) nav += link("/teacher", "Teacher panel");
            if (admin()) nav += link("/admin", "Admin panel");
            nav += form("/logout") + endForm("Sign out");
        }
        return """
            <!doctype html><html lang="en">
           
            <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width,initial-scale=1">
            <link rel="icon" href="/assets/logo.svg"><link rel="stylesheet" href="/assets/style.css">
            <link rel="stylesheet" href="/assets/layout.css">
            <script defer src="/assets/import.js"></script>
            <title>%s · LearnForFree</title>
            </head>
            
            <body>
            <header>
            <div class="row spread bar">
            <a class="row brand" href="/">
            <img src="/assets/logo.svg" alt="">LearnForFree
            </a>
            <nav class="row" aria-label="Main navigation">%s</nav>
            </div>
            </header>
            <main>%s</main>
            <footer class="row spread">
            <strong>LearnForFree</strong>
            <span>Free courses for every subject</span>
            </footer>
            </body>
            </html>
            """
                .formatted(escapeHtml(title), nav, body);
    }
}
