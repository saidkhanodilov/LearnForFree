// Store.java does these 5 jobs:
//     1. path() checks the ID and builds the file path, like data/lessons/halves.properties.
//     2. find() loads one item by ID, or returns null if its file is missing.
//     3. list() loads all items in one folder, oldest first.
//     4. children() finds items with the same parent, like all lessons in one unit.
//     5. save() writes a new or edited item to its file.
package learnforfree;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.time.Instant;

class Store {
    static class Row implements Comparable<Row> {
        private final String id;
        private final Properties fields = new Properties();

        Row(String id) {

            this.id = id;
        }

        String id() {

            return id;
        }

        String get(String key) {

            return fields.getProperty(key, "");
        }

        private Instant createdAt() {
            String date = get("created");
            if (date.isEmpty()) return Instant.MIN;
            return Instant.parse(date);
        }

        @Override
        public int compareTo(Row other) {
            int byDate = createdAt().compareTo(other.createdAt());
            if (byDate != 0) return byDate;
            return id.compareTo(other.id);
        }

        void set(String key, String value) {

            fields.setProperty(key, value);
        }
    }

    private final Path root;

    Store(Path root) {

        this.root = root;
    }

    private Path path(String table, String id) {
        if (!id.matches("[a-zA-Z0-9_-]{1,120}"))
            throw new IllegalArgumentException("Invalid record ID.");
        return root.resolve(table).resolve(id + ".properties");
    }

    Row find(String table, String id) throws IOException {
        Path file = path(table, id);
        if (!Files.exists(file)) return null;
        Row row = new Row(id);
        try (BufferedReader reader = Files.newBufferedReader(file)) {
            row.fields.load(reader);
        }
        return row;
    }

    List<Row> list(String table) throws IOException {
        List<Row> rows = new ArrayList<>();
        Path directory = root.resolve(table);
        if (Files.isDirectory(directory)) {
            try (var files = Files.newDirectoryStream(directory, "*.properties")) {
                for (Path file : files) {
                    String filename = file.getFileName().toString();
                    rows.add(find(table, filename.substring(0, filename.lastIndexOf('.'))));
                }
            }
        }
        Collections.sort(rows);
        return rows;
    }

    List<Row> children(String table, String parent) throws IOException {
        List<Row> matches = new ArrayList<>();
        for (Row row : list(table)) {
            if (parent.equals(row.get("parent"))) matches.add(row);
        }
        return matches;
    }

    void save(String table, Row row) throws IOException {
        Path file = path(table, row.id());
        Files.createDirectories(file.getParent());
        row.fields.putIfAbsent("created", Instant.now().toString());
        Path tmp = Files.createTempFile(file.getParent(), "save-", ".tmp");
        try {
            try (var writer = Files.newBufferedWriter(tmp)) {
                row.fields.store(writer, null);
            }
            Files.move(
                    tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
