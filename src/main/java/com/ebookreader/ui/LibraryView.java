package com.ebookreader.ui;

import com.ebookreader.App;
import com.ebookreader.model.Book;
import com.ebookreader.service.LibraryService;
import com.ebookreader.service.PreferencesService;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import javafx.stage.FileChooser;

import java.io.File;
import java.util.List;

/**
 * The main library screen: a grid of book cards with search and add-book controls.
 */
public class LibraryView {

    private final BorderPane root = new BorderPane();
    private final LibraryService library;
    private final PreferencesService prefs;
    private FlowPane bookGrid;
    private TextField searchField;

    public LibraryView(LibraryService library, PreferencesService prefs) {
        this.library = library;
        this.prefs = prefs;
        build();
        applyTheme();
    }

    public BorderPane getRoot() { return root; }

    // ── Build ────────────────────────────────────────────────────────────────

    private void build() {
        root.setTop(buildTopBar());
        root.setCenter(buildBookGrid());
        root.setBottom(buildStatusBar());
    }

    private HBox buildTopBar() {
        Label title = new Label("EBook Reader");
        title.setFont(Font.font("System", FontWeight.BOLD, 22));
        title.setTextFill(Color.WHITE);

        searchField = new TextField();
        searchField.setPromptText("Search library…");
        searchField.setPrefWidth(280);
        searchField.textProperty().addListener((obs, o, n) -> refreshGrid(library.searchByMetadata(n)));
        searchField.setStyle("-fx-background-radius: 16; -fx-padding: 6 14;");

        Button addBtn = new Button("+ Add Book");
        addBtn.setStyle("""
            -fx-background-color: #4ade80;
            -fx-text-fill: #0f172a;
            -fx-font-weight: bold;
            -fx-background-radius: 8;
            -fx-padding: 8 18;
            -fx-cursor: hand;
            """);
        addBtn.setOnAction(e -> onAddBook());

        ToggleButton themeBtn = new ToggleButton("☾");
        themeBtn.setStyle("-fx-background-radius: 20; -fx-font-size: 16; -fx-cursor: hand;");
        themeBtn.setSelected("dark".equals(prefs.getTheme()));
        themeBtn.selectedProperty().addListener((obs, o, n) -> {
            prefs.setTheme(n ? "dark" : "light");
            applyTheme();
        });

        HBox bar = new HBox(16, title, searchField, new Spacer(), addBtn, themeBtn);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(14, 20, 14, 20));
        bar.setStyle("-fx-background-color: #1e293b;");
        return bar;
    }

    private ScrollPane buildBookGrid() {
        bookGrid = new FlowPane();
        bookGrid.setHgap(20);
        bookGrid.setVgap(20);
        bookGrid.setPadding(new Insets(24));

        refreshGrid(library.getBooks());

        ScrollPane scroll = new ScrollPane(bookGrid);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent;");
        return scroll;
    }

    private HBox buildStatusBar() {
        Label status = new Label();
        status.setStyle("-fx-text-fill: #64748b; -fx-font-size: 12;");
        library.getBooks(); // ensure list is up to date
        status.setText(library.getBooks().size() + " book(s) in library");

        HBox bar = new HBox(status);
        bar.setPadding(new Insets(6, 20, 6, 20));
        bar.setStyle("-fx-background-color: #f1f5f9; -fx-border-color: #e2e8f0; -fx-border-width: 1 0 0 0;");
        return bar;
    }

    // ── Refresh ──────────────────────────────────────────────────────────────

    private void refreshGrid(List<Book> books) {
        bookGrid.getChildren().clear();
        if (books.isEmpty()) {
            Label empty = new Label("No books found.\nClick \"+ Add Book\" to import an EPUB.");
            empty.setTextAlignment(TextAlignment.CENTER);
            empty.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 16;");
            bookGrid.getChildren().add(empty);
        } else {
            for (Book book : books) {
                bookGrid.getChildren().add(buildBookCard(book));
            }
        }
    }

    // ── Book card ────────────────────────────────────────────────────────────

    private VBox buildBookCard(Book book) {
        // Cover image
        ImageView cover = new ImageView();
        cover.setFitWidth(140);
        cover.setFitHeight(200);
        cover.setPreserveRatio(false);

        if (!book.getCoverImagePath().isEmpty()) {
            try {
                Image img = new Image("file:" + book.getCoverImagePath(), 140, 200, false, true, true);
                cover.setImage(img);
            } catch (Exception ignored) {}
        }

        if (cover.getImage() == null || cover.getImage().isError()) {
            cover.setImage(placeholderCover(book.getTitle()));
        }

        // Labels
        Label titleLbl = new Label(book.getTitle());
        titleLbl.setWrapText(true);
        titleLbl.setMaxWidth(140);
        titleLbl.setFont(Font.font("System", FontWeight.SEMI_BOLD, 13));
        titleLbl.setStyle("-fx-text-fill: #1e293b;");

        Label authorLbl = new Label(book.getAuthor());
        authorLbl.setWrapText(true);
        authorLbl.setMaxWidth(140);
        authorLbl.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11;");

        // Context menu: remove book
        ContextMenu ctx = new ContextMenu();
        MenuItem remove = new MenuItem("Remove from library");
        remove.setOnAction(e -> {
            library.removeBook(book);
            refreshGrid(library.getBooks());
        });
        ctx.getItems().add(remove);

        VBox card = new VBox(8, cover, titleLbl, authorLbl);
        card.setAlignment(Pos.TOP_CENTER);
        card.setPadding(new Insets(12));
        card.setMaxWidth(164);
        card.setStyle("""
            -fx-background-color: white;
            -fx-background-radius: 10;
            -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.12), 8, 0, 0, 2);
            -fx-cursor: hand;
            """);

        card.setOnMouseClicked(e -> {
            if (e.getButton().name().equals("SECONDARY")) {
                ctx.show(card, e.getScreenX(), e.getScreenY());
            } else {
                App.openBook(book);
            }
        });

        card.setOnMouseEntered(e -> card.setStyle("""
            -fx-background-color: #f0f9ff;
            -fx-background-radius: 10;
            -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.22), 14, 0, 0, 4);
            -fx-cursor: hand;
            """));

        card.setOnMouseExited(e -> card.setStyle("""
            -fx-background-color: white;
            -fx-background-radius: 10;
            -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.12), 8, 0, 0, 2);
            -fx-cursor: hand;
            """));

        return card;
    }

    /** Generate a simple colored placeholder image using a Canvas snapshot. */
    private Image placeholderCover(String title) {
        // Use Canvas to draw a simple colored placeholder
        javafx.scene.canvas.Canvas canvas = new javafx.scene.canvas.Canvas(140, 200);
        javafx.scene.canvas.GraphicsContext gc = canvas.getGraphicsContext2D();

        // Pick a background color deterministically from the title
        String[] colors = {"#6366f1","#f59e0b","#10b981","#ef4444","#3b82f6","#8b5cf6","#ec4899"};
        int colorIdx = Math.abs(title.hashCode()) % colors.length;
        gc.setFill(javafx.scene.paint.Color.web(colors[colorIdx]));
        gc.fillRoundRect(0, 0, 140, 200, 10, 10);

        // Draw first letter(s)
        gc.setFill(javafx.scene.paint.Color.WHITE);
        gc.setFont(Font.font("System", FontWeight.BOLD, 42));
        String initials = getInitials(title);
        gc.setTextAlign(javafx.scene.text.TextAlignment.CENTER);
        gc.setTextBaseline(javafx.geometry.VPos.CENTER);
        gc.fillText(initials, 70, 85);

        // Draw title at bottom
        gc.setFont(Font.font("System", 11));
        gc.setFill(javafx.scene.paint.Color.web("#ffffffcc"));
        String shortTitle = title.length() > 18 ? title.substring(0, 16) + "…" : title;
        gc.fillText(shortTitle, 70, 170);

        // Snapshot to Image
        javafx.scene.SnapshotParameters sp = new javafx.scene.SnapshotParameters();
        sp.setFill(javafx.scene.paint.Color.TRANSPARENT);
        return canvas.snapshot(sp, null);
    }

    private String getInitials(String title) {
        String[] words = title.trim().split("\\s+");
        if (words.length == 0) return "?";
        if (words.length == 1) return words[0].substring(0, Math.min(2, words[0].length())).toUpperCase();
        return ("" + words[0].charAt(0) + words[1].charAt(0)).toUpperCase();
    }

    // ── Actions ──────────────────────────────────────────────────────────────

    private void onAddBook() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Open EPUB File");
        chooser.getExtensionFilters().add(
            new FileChooser.ExtensionFilter("EPUB Files", "*.epub"));

        List<File> files = chooser.showOpenMultipleDialog(App.getPrimaryStage());
        if (files == null || files.isEmpty()) return;

        for (File file : files) {
            Book book = library.addBook(file.getAbsolutePath());
            if (book == null) {
                new Alert(Alert.AlertType.ERROR,
                    "Could not parse: " + file.getName(), ButtonType.OK).showAndWait();
            }
        }
        refreshGrid(library.getBooks());
    }

    // ── Theme ────────────────────────────────────────────────────────────────

    private void applyTheme() {
        boolean dark = "dark".equals(prefs.getTheme());
        String bg     = dark ? "#0f172a" : "#f8fafc";
        String cardBg = dark ? "#1e293b" : "white";
        String fg     = dark ? "#f1f5f9" : "#1e293b";

        bookGrid.setStyle("-fx-background-color: " + bg + ";");
        root.setStyle("-fx-background-color: " + bg + ";");

        // Re-style all existing cards
        bookGrid.getChildren().stream()
            .filter(n -> n instanceof VBox)
            .map(n -> (VBox) n)
            .forEach(card -> {
                card.setStyle(String.format("""
                    -fx-background-color: %s;
                    -fx-background-radius: 10;
                    -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.15), 8, 0, 0, 2);
                    -fx-cursor: hand;
                    """, cardBg));
                card.getChildren().stream()
                    .filter(n -> n instanceof Label)
                    .map(n -> (Label) n)
                    .forEach(lbl -> lbl.setStyle("-fx-text-fill: " + fg + ";"));
            });
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private static class Spacer extends Region {
        Spacer() { HBox.setHgrow(this, Priority.ALWAYS); }
    }
}
