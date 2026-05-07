package com.ebookreader.service;

import com.ebookreader.model.Annotation;
import com.ebookreader.model.Book;
import com.ebookreader.parser.EPUBParser;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Manages the user's book collection: add, remove, search, and persist.
 *
 * Storage: ~/.epub-reader/library.properties (book paths) +
 *          ~/.epub-reader/annotations/<bookId>.txt (per-book annotations).
 */
public class LibraryService {

    private static final Path DATA_DIR =
        Paths.get(System.getProperty("user.home"), ".epub-reader");
    private static final Path LIBRARY_FILE = DATA_DIR.resolve("library.properties");
    private static final Path ANNOTATIONS_DIR = DATA_DIR.resolve("annotations");

    private final EPUBParser parser = new EPUBParser();
    private final List<Book> books = new ArrayList<>();

    public LibraryService() {
        try {
            Files.createDirectories(DATA_DIR);
            Files.createDirectories(ANNOTATIONS_DIR);
            loadLibrary();
        } catch (IOException e) {
            System.err.println("Warning: could not initialise library storage – " + e.getMessage());
        }
    }

    // ── Collection management ────────────────────────────────────────────────

    /**
     * Parse and add an EPUB to the library.  No-op if it already exists.
     *
     * @return the newly-added Book, or null on failure
     */
    public Book addBook(String epubPath) {
        if (books.stream().anyMatch(b -> b.getEpubPath().equals(epubPath))) {
            return books.stream().filter(b -> b.getEpubPath().equals(epubPath))
                .findFirst().orElse(null);
        }
        try {
            Book book = parser.parse(epubPath);
            loadAnnotations(book);
            books.add(book);
            saveLibrary();
            return book;
        } catch (IOException e) {
            System.err.println("Failed to add book: " + e.getMessage());
            return null;
        }
    }

    public void removeBook(Book book) {
        books.remove(book);
        saveLibrary();
    }

    public List<Book> getBooks() {
        return Collections.unmodifiableList(books);
    }

    // ── Search ───────────────────────────────────────────────────────────────

    /**
     * Search metadata (title + author) across the entire library.
     * Returns books whose title or author contains the query (case-insensitive).
     */
    public List<Book> searchByMetadata(String query) {
        if (query == null || query.isBlank()) return getBooks();
        String lower = query.toLowerCase();
        return books.stream()
            .filter(b -> b.getTitle().toLowerCase().contains(lower)
                      || b.getAuthor().toLowerCase().contains(lower))
            .collect(Collectors.toList());
    }

    /**
     * Full-text search across all chapter XHTML files of all books.
     * Returns a list of result descriptors: "BookTitle / ChapterTitle: …snippet…".
     */
    public List<String> searchFullText(String query) {
        List<String> results = new ArrayList<>();
        if (query == null || query.isBlank()) return results;
        String lower = query.toLowerCase();

        for (Book book : books) {
            book.getChapters().forEach(chapter -> {
                try {
                    String text = stripHtml(Files.readString(Paths.get(chapter.getAbsolutePath())));
                    int idx = text.toLowerCase().indexOf(lower);
                    while (idx >= 0 && results.size() < 200) {
                        int start = Math.max(0, idx - 40);
                        int end   = Math.min(text.length(), idx + query.length() + 60);
                        String snippet = "…" + text.substring(start, end).replace('\n', ' ') + "…";
                        results.add(book.getTitle() + " / " + chapter.getDisplayTitle() + ": " + snippet);
                        idx = text.toLowerCase().indexOf(lower, idx + 1);
                    }
                } catch (IOException ignored) {}
            });
        }
        return results;
    }

    // ── Annotations ──────────────────────────────────────────────────────────

    public void saveAnnotations(Book book) {
        String bookId = bookId(book);
        Path file = ANNOTATIONS_DIR.resolve(bookId + ".txt");
        try (PrintWriter pw = new PrintWriter(new FileWriter(file.toFile()))) {
            for (Annotation a : book.getAnnotations()) {
                pw.println(a.serialize());
            }
        } catch (IOException e) {
            System.err.println("Could not save annotations: " + e.getMessage());
        }
    }

    private void loadAnnotations(Book book) {
        String bookId = bookId(book);
        Path file = ANNOTATIONS_DIR.resolve(bookId + ".txt");
        if (!file.toFile().exists()) return;
        try (BufferedReader br = new BufferedReader(new FileReader(file.toFile()))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (!line.isBlank()) {
                    Annotation a = Annotation.deserialize(line);
                    if (a != null) book.getAnnotations().add(a);
                }
            }
        } catch (IOException e) {
            System.err.println("Could not load annotations: " + e.getMessage());
        }
    }

    // ── Persistence ──────────────────────────────────────────────────────────

    private void saveLibrary() {
        Properties props = new Properties();
        props.setProperty("book.count", String.valueOf(books.size()));
        for (int i = 0; i < books.size(); i++) {
            props.setProperty("book." + i + ".path", books.get(i).getEpubPath());
            props.setProperty("book." + i + ".chapterIndex",
                String.valueOf(books.get(i).getCurrentChapterIndex()));
        }
        try (OutputStream os = new FileOutputStream(LIBRARY_FILE.toFile())) {
            props.store(os, "EBook Reader Library");
        } catch (IOException e) {
            System.err.println("Could not save library: " + e.getMessage());
        }
    }

    private void loadLibrary() {
        if (!LIBRARY_FILE.toFile().exists()) return;
        Properties props = new Properties();
        try (InputStream is = new FileInputStream(LIBRARY_FILE.toFile())) {
            props.load(is);
        } catch (IOException e) {
            System.err.println("Could not load library: " + e.getMessage());
            return;
        }

        int count = Integer.parseInt(props.getProperty("book.count", "0"));
        for (int i = 0; i < count; i++) {
            String path = props.getProperty("book." + i + ".path");
            if (path == null || !new File(path).exists()) continue;
            try {
                Book book = parser.parse(path);
                int chIdx = Integer.parseInt(
                    props.getProperty("book." + i + ".chapterIndex", "0"));
                if (chIdx >= 0 && chIdx < book.getChapters().size()) {
                    book.setCurrentChapterIndex(chIdx);
                }
                loadAnnotations(book);
                books.add(book);
            } catch (IOException e) {
                System.err.println("Skipping unreadable book: " + path);
            }
        }
    }

    /** Persist the current chapter index for a book (called when reader closes). */
    public void saveReadingPosition(Book book) {
        saveLibrary();
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private String bookId(Book book) {
        return Paths.get(book.getEpubPath()).getFileName().toString()
            .replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    /** Very lightweight HTML stripper – removes tags and decodes common entities. */
    static String stripHtml(String html) {
        return html
            .replaceAll("<[^>]*>", " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replaceAll("\\s{2,}", " ")
            .trim();
    }
}
