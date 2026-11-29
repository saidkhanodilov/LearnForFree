// Main web server: 5 jobs
//     1. Start server on port 8080 and lock data folder
//     2. Send static files (CSS, images, fonts)
//     3. Read URL parameters and form inputs
//     4. Route GET requests to right HTML page
//     5. Process POST actions and redirect user

package learnforfree;

import static learnforfree.Web.*;

import com.sun.net.httpserver.*;

import java.io.*;
import java.net.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class App {
    private static final Map<String, String> ASSET_TYPES =
            Map.of(
                    "/assets/style.css", "text/css",
                    "/assets/layout.css", "text/css",
                    "/assets/import.js", "text/javascript",
                    "/assets/logo.svg", "image/svg+xml",
                    "/assets/open-book.webp", "image/webp",
                    "/assets/bricolage.ttf", "font/ttf",
                    "/assets/jakarta.woff2", "font/woff2");
    private final Store db;
    private final LivePoll live = new LivePoll(); // Poll Manager for the whole classroom
    private final Accounts accounts; // Handles Users and Signin

    App(Store db) {
        this.db = db;
        accounts = new Accounts(db);
    }

    public static void main(String[] args) throws Exception {
        Path data = Path.of("data");
        Files.createDirectories(data); // creates data folder if it is missing
        var channel = FileChannel.open(data.resolve("app.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        var lock = channel.tryLock();
        if (lock == null) throw new IOException("Another copy is using this data folder.");
        App app = new App(new Store(data));
        if (args.length == 1 && args[0].equals("owner")) {
            try {
                app.accounts.setupOwner();
            } finally {
                lock.release();
                channel.close();
            }
            return;
        }
        int port = Integer.getInteger("lff.port", 8080);
        String address = System.getProperty("lff.bind", "127.0.0.1");
        HttpServer server = HttpServer.create(new InetSocketAddress(address, port), 0);
        server.createContext("/", app::handle);
        // One request at a time keeps sign-ups and file updates in order for the classroom demo.
        server.start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> stopServer(server, channel))); // control c shuts down
        System.out.println("Open http://localhost:" + port);
    }

    private static void stopServer(HttpServer server, FileChannel channel) {
        server.stop(0);
        try {
            channel.close();
        } catch (IOException error) {
            System.err.println(error.getMessage());
        }
    }

    private void handle(HttpExchange request) throws IOException {
        Web web = null;
        try {
            String route = request.getRequestURI().getPath(); // /submit
            boolean post = request.getRequestMethod().equals("POST");  // Saving/Changin data
            if (!post && !request.getRequestMethod().equals("GET"))   // Calls page() to build HTML
                throw new Problem(405, "Unsupported method."); // 405 not allowed
            if (!post && route.startsWith("/assets/")) {
                asset(request, route);
                return;
            }
            Map<String, String> fields = readFields(request, post);
            Accounts.Session session = accounts.forRequest(request, post, fields.get("token"));
            web = new Web(db, session, fields);
            if (post) {
                String next = change(route, web, request);
                request.getResponseHeaders().set("Location", next);
                request.sendResponseHeaders(303, -1); // 303 means follow that address | -1 means no responcse body
            } else {
                if (route.equals("/live") && live.shouldRefresh(web)) { // if it wants refresh
                    request.getResponseHeaders().set("Refresh", "3");
                }
                send(request, 200, page(route, web)); // 200 means OK
            }
        } catch (Problem error) {
            error(request, web, error.status, error.getMessage());
        } catch (IllegalArgumentException error) {
            error(request, web, 400, error.getMessage()); // bad request
        } catch (Exception error) {
            error.printStackTrace();
            error(
                    request,
                    web,
                    500, // 500 internal server error
                    "Could not finish that action. Check the terminal for details.");
        } finally {
            request.close();
        }
    }

    private Map<String, String> readFields(HttpExchange request, boolean post) throws IOException {
        String encoded = request.getRequestURI().getRawQuery(); // get the raw query like q=hello%20world
        if (post) {
            byte[] bytes = request.getRequestBody().readNBytes(480001);
            if (bytes.length > 480000) throw new Problem(413, "This lesson is too long."); // 480000 maximum byte
            encoded = new String(bytes, StandardCharsets.UTF_8); // turns bytes into text
        }
        Map<String, String> fields = new HashMap<>();
        if (encoded != null)
            for (String field : encoded.split("&")) { // Split the raw query string into key-value pairs, decode them, and store in a map
                String[] pair = field.split("=", 2);
                if (pair.length == 2) fields.put(decode(pair[0]), decode(pair[1]));
            }
        return fields;
    }

    private String page(String route, Web page) throws IOException, InterruptedException { // decides what to show
        Learning learn = new Learning(page);
        Studio studio = new Studio(page);
        switch (route) {
            case "/":
                return learn.home();
            case "/live":
                return live.page(page);
            case "/library":
                return learn.library();
            case "/course":
                return learn.course();
            case "/lesson":
                return learn.lesson();
            case "/quiz":
                return new Quiz(page).quiz();
            case "/result":
                return new Quiz(page).result();
            case "/progress":
                return learn.progress();
            case "/signup":
            case "/signin":
                return accountForm(page, route);
            case "/teacher":
                return studio.panel();
            case "/edit":
                return studio.editor();
            case "/admin":
                return studio.adminPanel();
            default:
                throw new Problem(404, "Page not found.");
        }
    }

    private String change(String route, Web page, HttpExchange request) throws Exception {
        if (route.equals("/signup") || route.equals("/signin")) {
            return signIn(route, page, request);
        }
        page.signedIn();
        Learning learn = new Learning(page);
        Studio studio = new Studio(page);
        switch (route) {
            case "/start-poll":
                return live.start(page);
            case "/vote":
                return live.vote(page);
            case "/close-poll":
                return live.close(page);
            case "/logout":
                accounts.start(request, "");
                return "/";
            case "/complete":
                return learn.complete();
            case "/submit":
                return new Quiz(page).submitQuiz();
            case "/role":
                return studio.setRole();
            case "/new-course":
                return studio.createCourse();
            case "/new-unit":
                return studio.createUnit();
            case "/save-lesson":
                return studio.saveLesson();
            case "/save-question":
                return studio.saveQuestion();
            default:
                throw new Problem(404, "Action not found.");
        }
    }

    private String signIn(String route, Web page, HttpExchange request) throws IOException {
        String name = page.value("name").strip().toLowerCase(Locale.ROOT);
        String pass = page.value("password");
        if (route.equals("/signup")) {
            if (name.equals("owner"))
                throw new IllegalArgumentException("Choose a different username.");
            accounts.create(name, pass, "learner");
        } else if (!name.matches("[a-z0-9_-]{3,30}")
                || pass.length() > 128
                || !accounts.matches(db.find("users", name), pass)) {
            throw new Problem(401, "Username or password did not match.");
        }
        accounts.start(request, name);
        String role = db.find("users", name).get("role");
        if (role.equals("admin")) return "/admin";
        if (role.equals("teacher")) return "/teacher";
        return "/library";
    }

    private String accountForm(Web page, String route) throws IOException {
        String file = "/pages/signin.html";
        String title = "Welcome back";
        if (route.equals("/signup")) {
            file = "/pages/signup.html";
            title = "Create your account";
        }

        try (InputStream source = App.class.getResourceAsStream(file)) {
            if (source == null) throw new IOException("Missing account form: " + file);
            String html = new String(source.readAllBytes(), StandardCharsets.UTF_8);
            html = html.replace("{{token}}", escapeHtml(page.session.formKey));
            return page.layout(title, html);
        }
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private void asset(HttpExchange r, String path) throws IOException {
        String mime = ASSET_TYPES.get(path); // checks file type css or png
        if (mime == null) throw new Problem(404, "File not found.");
        try (var in = App.class.getResourceAsStream(path)) {
            byte[] bytes = in.readAllBytes();
            r.getResponseHeaders().set("Content-Type", mime);
            r.sendResponseHeaders(200, bytes.length);
            r.getResponseBody().write(bytes); // sends the actual file data to the browser
        }
    }

    private void error(HttpExchange r, Web web, int status, String message) throws IOException {
        String body =
                "<section class='paper auth'><h1>Check your request</h1><p>"
                        + escapeHtml(message)
                        + "</p>"
                        + link("/signin", "Sign in")
                        + " · "
                        + link("/", "Home")
                        + "</section>";
        send(r, status, web == null ? body : web.layout("Request", body));
    }


    //HTTP network protocol stricly required it.
    private void send(HttpExchange r, int status, String html) throws IOException {
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        var h = r.getResponseHeaders();
        h.set("Content-Type", "text/html; charset=utf-8"); // if not might display raw html
        h.set("Cache-Control", "no-store"); // if not might still see logout account details
        h.set(
                "Content-Security-Policy",
                "default-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'"); // prevents hackers from interruption of data exchange
        h.set("X-Content-Type-Options", "nosniff"); // prevent hackers from innocent looking text files
        r.sendResponseHeaders(status, bytes.length);
        r.getResponseBody().write(bytes);
    }
}
