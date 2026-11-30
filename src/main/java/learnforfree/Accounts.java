
// Accounts handles user sign-ups and logins with 5 main jobs:
// 1. Creates new user accounts and saves their roles.
// 2. Scrambles and checks passwords safely so they are never stored as plain text.
// 3. Creates random secret codes for login cookies and web forms.
// 4. Tracks active user logins with cookies that expire after 8 hours.
// 5. Sets up the first main "owner" admin account from the terminal.


package learnforfree;

import com.sun.net.httpserver.HttpExchange;

import java.io.*;
import java.security.*;
import java.util.*;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

class Accounts {
    private final Store store;
    private final SecureRandom random = new SecureRandom();

    static class Session {
        final String name;
        final String formKey;
        final long expires;

        Session(String name, String formKey, long expires) {
            this.name = name;
            this.formKey = formKey;
            this.expires = expires;
        }
    }

    private final Map<String, Session> sessions = new HashMap<>();

    Accounts(Store store) {
        this.store = store;
    }

    String token() {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    // The salt makes the same password produce a different stored value for each account.
    private byte[] hash(String password, String salt) {
        byte[] saltBytes = Base64.getDecoder().decode(salt);
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), saltBytes, 600000, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec)
                    .getEncoded();
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException(error);
        } finally {
            spec.clearPassword();
        }
    }

    void create(String name, String password, String role) throws IOException {
        if (!name.matches("[a-z0-9_-]{3,30}"))
            throw new IllegalArgumentException(
                    "Use 3–30 letters, numbers, hyphens or underscores for the username.");
        if (password.length() < 10 || password.length() > 128)
            throw new IllegalArgumentException("Choose a password of 10–128 characters.");
        if (store.find("users", name) != null)
            throw new IllegalArgumentException("This username is already in use.");
        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        String salt = Base64.getEncoder().encodeToString(bytes);
        String digest = Base64.getEncoder().encodeToString(hash(password, salt));
        Store.Row user = new Store.Row(name);
        user.set("role", role);
        user.set("salt", salt);
        user.set("digest", digest);
        store.save("users", user);
    }

    boolean matches(Store.Row user, String password) {
        return user != null
                && MessageDigest.isEqual(
                        hash(password, user.get("salt")),
                        Base64.getDecoder().decode(user.get("digest")));
    }

    private String cookie(HttpExchange request) {
        String header = request.getRequestHeaders().getFirst("Cookie");
        if (header != null) {
            for (String cookie : header.split(";")) {
                if (cookie.strip().startsWith("lff=")) return cookie.strip().substring(4);
            }
        }
        return "";
    }

    Session current(HttpExchange request) {
        long now = System.currentTimeMillis();
        sessions.values().removeIf(session -> session.expires <= now);
        return sessions.get(cookie(request));
    }

    Session forRequest(HttpExchange request, boolean post, String formToken) {
        Session session = current(request);
        if (post && (session == null || !session.formKey.equals(formToken))) {
            throw new Web.Problem(403, "This form expired. Reopen it and try again.");
        }
        if (session == null) return start(request, "");
        return session;
    }

    Session start(HttpExchange request, String name) {
        sessions.remove(cookie(request));
        String id = token();
        Session session = new Session(name, token(), System.currentTimeMillis() + 8 * 3600000L);
        sessions.put(id, session);
        String secure = Boolean.getBoolean("lff.secureCookie") ? "; Secure" : "";
        request.getResponseHeaders()
                .add("Set-Cookie", "lff=" + id + "; Path=/; HttpOnly; SameSite=Lax" + secure);
        return session;
    }

    void setupOwner() throws IOException {
        if (store.find("users", "owner") != null)
            throw new IllegalArgumentException("The owner account already exists.");
        Console console = System.console();
        if (console == null)
            throw new IllegalArgumentException("Run owner setup in an interactive terminal.");
        char[] password = console.readPassword("Choose a password for owner (10+ characters): ");
        if (password == null) {
            System.out.println("Owner setup cancelled.");
            return;
        }
        create("owner", new String(password), "admin");
        System.out.println("Admin account created. Sign in as owner.");
    }
}
