package com.ebookreader;

import com.ebookreader.model.Book;
import com.ebookreader.service.LibraryService;
import com.ebookreader.service.PreferencesService;
import com.ebookreader.ui.LibraryView;
import com.ebookreader.ui.ReaderView;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * Entry point for the Java EBook Reader.
 *
 * Implements the Coding Challenges EBook Reader spec:
 *   Step 1 – EPUB parsing, chapter navigation, CSS rendering
 *   Step 2 – Library management, cover images, full-text search
 *   Step 3 – Light / Dark / Sepia themes, font family & size, line spacing,
 *             persistent preferences
 *   Step 4 – Text highlighting and annotations (with persistence)
 *
 * Run with:  mvn javafx:run
 * Or build:  mvn package  →  java -jar target/epub-reader-1.0-SNAPSHOT.jar
 */
public class App extends Application {

    private static Stage        primaryStage;
    private static LibraryService    library;
    private static PreferencesService prefs;

    @Override
    public void start(Stage stage) {
        primaryStage = stage;
        library = new LibraryService();
        prefs   = new PreferencesService();

        stage.setTitle("Java EBook Reader");
        stage.setMinWidth(900);
        stage.setMinHeight(600);
        stage.setWidth(1200);
        stage.setHeight(800);

        showLibrary();
        stage.show();
    }

    // ── Scene transitions ────────────────────────────────────────────────────

    public static void showLibrary() {
        LibraryView view = new LibraryView(library, prefs);
        primaryStage.setScene(new Scene(view.getRoot(), primaryStage.getWidth(), primaryStage.getHeight()));
        primaryStage.setTitle("Java EBook Reader");
    }

    public static void openBook(Book book) {
        ReaderView view = new ReaderView(book, library, prefs);
        primaryStage.setScene(new Scene(view.getRoot(), primaryStage.getWidth(), primaryStage.getHeight()));
        primaryStage.setTitle(book.getTitle() + " — Java EBook Reader");
    }

    public static Stage getPrimaryStage() { return primaryStage; }

    // ── Main ─────────────────────────────────────────────────────────────────

    public static void main(String[] args) {
        launch(args);
    }
}
