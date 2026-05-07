package com.ebookreader.ui;

import com.ebookreader.App;
import com.ebookreader.model.Annotation;
import com.ebookreader.model.Book;
import com.ebookreader.model.Chapter;
import com.ebookreader.model.TocItem;
import com.ebookreader.service.LibraryService;
import com.ebookreader.service.PreferencesService;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.collections.FXCollections;
import javafx.concurrent.Worker;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebView;

import java.io.File;
import java.util.List;
import java.util.UUID;

/**
 * The reader screen: toolbar + TOC sidebar + WebView content pane.
 *
 * Features implemented:
 *  - Chapter navigation (prev / next, TOC click)
 *  - CSS injection for theme, font-family, font-size, line-height, margins
 *  - In-page find (Ctrl+F / search bar)
 *  - Highlight selected text with annotation storage
 *  - Font family / size controls
 *  - Light / Dark / Sepia themes
 *  - TOC TreeView with expand/collapse
 */
public class ReaderView {

    private final BorderPane root = new BorderPane();
    private final Book book;
    private final LibraryService library;
    private final PreferencesService prefs;

    private WebView webView;
    private WebEngine engine;
    private Label chapterLabel;
    private Label progressLabel;
    private TextField findField;
    private TreeView<TocItem> tocTree;

    public ReaderView(Book book, LibraryService library, PreferencesService prefs) {
        this.book    = book;
        this.library = library;
        this.prefs   = prefs;
        build();
        loadCurrentChapter();
    }

    public BorderPane getRoot() { return root; }

    // ── Build ────────────────────────────────────────────────────────────────

    private void build() {
        root.setTop(buildToolbar());

        SplitPane split = new SplitPane();
        split.setOrientation(Orientation.HORIZONTAL);
        split.getItems().addAll(buildTocPanel(), buildWebPane());
        split.setDividerPositions(0.22);
        root.setCenter(split);
    }

    // ── Toolbar ──────────────────────────────────────────────────────────────

    private HBox buildToolbar() {
        // Back to library
        Button backBtn = iconButton("◀ Library");
        backBtn.setOnAction(e -> {
            library.saveReadingPosition(book);
            library.saveAnnotations(book);
            App.showLibrary();
        });

        // Chapter nav
        Button prevBtn = iconButton("‹ Prev");
        prevBtn.setOnAction(e -> {
            if (book.hasPrevChapter()) { book.prevChapter(); loadCurrentChapter(); }
        });

        Button nextBtn = iconButton("Next ›");
        nextBtn.setOnAction(e -> {
            if (book.hasNextChapter()) { book.nextChapter(); loadCurrentChapter(); }
        });

        chapterLabel = new Label();
        chapterLabel.setMaxWidth(300);
        chapterLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 13; -fx-text-fill: white;");

        progressLabel = new Label();
        progressLabel.setStyle("-fx-font-size: 11; -fx-text-fill: #94a3b8;");

        // ── Find in page ──
        findField = new TextField();
        findField.setPromptText("Find in page…");
        findField.setPrefWidth(180);
        findField.setStyle("-fx-background-radius: 12; -fx-padding: 4 10;");
        findField.textProperty().addListener((obs, o, n) -> findInPage(n, false));
        findField.setOnAction(e -> findInPage(findField.getText(), false));

        Button findNext = iconButton("↓");
        findNext.setOnAction(e -> findInPage(findField.getText(), false));
        Button findPrev = iconButton("↑");
        findPrev.setOnAction(e -> findInPage(findField.getText(), true));

        // ── Appearance controls ──
        ComboBox<String> fontBox = new ComboBox<>(FXCollections.observableArrayList(
            "Georgia, serif", "Palatino, serif", "Arial, sans-serif",
            "Helvetica, sans-serif", "Courier New, monospace"
        ));
        fontBox.setValue(prefs.getFontFamily());
        fontBox.setStyle("-fx-font-size: 11;");
        fontBox.setPrefWidth(155);
        fontBox.setOnAction(e -> {
            prefs.setFontFamily(fontBox.getValue());
            injectReaderCss();
        });

        Spinner<Integer> fontSizeSpinner = new Spinner<>(8, 48, prefs.getFontSize());
        fontSizeSpinner.setPrefWidth(70);
        fontSizeSpinner.setEditable(true);
        fontSizeSpinner.valueProperty().addListener((obs, o, n) -> {
            prefs.setFontSize(n);
            injectReaderCss();
        });

        // Theme toggle group
        ToggleGroup themeGroup = new ToggleGroup();
        ToggleButton lightBtn = themeToggle("☀", "light", themeGroup);
        ToggleButton darkBtn  = themeToggle("☾", "dark",  themeGroup);
        ToggleButton sepiaBtn = themeToggle("📜", "sepia", themeGroup);
        switch (prefs.getTheme()) {
            case "dark"  -> darkBtn.setSelected(true);
            case "sepia" -> sepiaBtn.setSelected(true);
            default      -> lightBtn.setSelected(true);
        }

        // Highlight button
        Button highlightBtn = iconButton("🖊 Highlight");
        highlightBtn.setStyle(highlightBtn.getStyle() + "-fx-background-color: #fbbf24;");
        highlightBtn.setOnAction(e -> highlightSelection());

        // Annotations panel toggle
        Button annoBtn = iconButton("📝 Notes");
        annoBtn.setOnAction(e -> showAnnotationsDialog());

        HBox toolbar = new HBox(8,
            backBtn, sep(), prevBtn, nextBtn, chapterLabel, progressLabel,
            new Spacer(),
            findPrev, findField, findNext, sep(),
            new Label("Font:"), fontBox, fontSizeSpinner, sep(),
            lightBtn, darkBtn, sepiaBtn, sep(),
            highlightBtn, annoBtn
        );
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(10, 14, 10, 14));
        toolbar.setStyle("-fx-background-color: #1e293b;");
        return toolbar;
    }

    private ToggleButton themeToggle(String label, String theme, ToggleGroup group) {
        ToggleButton btn = new ToggleButton(label);
        btn.setToggleGroup(group);
        btn.setStyle("""
            -fx-background-radius: 6;
            -fx-font-size: 14;
            -fx-cursor: hand;
            -fx-padding: 4 8;
            """);
        btn.selectedProperty().addListener((obs, o, selected) -> {
            if (selected) {
                prefs.setTheme(theme);
                applyRootTheme();
                injectReaderCss();
            }
        });
        return btn;
    }

    // ── TOC Sidebar ──────────────────────────────────────────────────────────

    private VBox buildTocPanel() {
        Label heading = new Label("Contents");
        heading.setFont(Font.font("System", FontWeight.BOLD, 13));
        heading.setStyle("-fx-text-fill: #94a3b8; -fx-padding: 8 12 4 12;");

        TreeItem<TocItem> root = new TreeItem<>(new TocItem(book.getTitle(), "", 0));
        root.setExpanded(true);
        buildTocTree(book.getTocItems(), root);

        tocTree = new TreeView<>(root);
        tocTree.setShowRoot(false);
        tocTree.setCellFactory(tv -> new TreeCell<>() {
            @Override
            protected void updateItem(TocItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText("  ".repeat(item.getDepth()) + item.getTitle());
                    setStyle("-fx-font-size: 12;");
                }
            }
        });

        tocTree.getSelectionModel().selectedItemProperty().addListener((obs, o, selected) -> {
            if (selected != null && selected.getValue() != null) {
                String href = selected.getValue().getHref();
                if (!href.isEmpty()) {
                    navigateToHref(href);
                }
            }
        });

        VBox panel = new VBox(heading, tocTree);
        VBox.setVgrow(tocTree, Priority.ALWAYS);
        panel.setStyle("-fx-background-color: #f8fafc; -fx-border-color: #e2e8f0; -fx-border-width: 0 1 0 0;");
        return panel;
    }

    private void buildTocTree(List<TocItem> items, TreeItem<TocItem> parent) {
        for (TocItem item : items) {
            TreeItem<TocItem> node = new TreeItem<>(item);
            node.setExpanded(item.getDepth() < 2);
            parent.getChildren().add(node);
            buildTocTree(item.getChildren(), node);
        }
    }

    // ── WebView pane ─────────────────────────────────────────────────────────

    private StackPane buildWebPane() {
        webView = new WebView();
        engine  = webView.getEngine();

        // Inject CSS after every page load
        engine.getLoadWorker().stateProperty().addListener(
            (ChangeListener<Worker.State>) (obs, oldState, newState) -> {
                if (newState == Worker.State.SUCCEEDED) {
                    injectReaderCss();
                    scrollToTop();
                }
            }
        );

        // Intercept link clicks so internal nav stays in the app
        engine.locationProperty().addListener((obs, oldUrl, newUrl) -> {
            if (newUrl != null && newUrl.startsWith("file://")) {
                // Check if this URL corresponds to a chapter in the spine
                for (int i = 0; i < book.getChapters().size(); i++) {
                    Chapter ch = book.getChapters().get(i);
                    String chUrl = "file://" + ch.getAbsolutePath().replace(File.separator, "/");
                    if (newUrl.startsWith(chUrl)) {
                        final int idx = i;
                        Platform.runLater(() -> {
                            book.setCurrentChapterIndex(idx);
                            updateChapterLabel();
                        });
                        break;
                    }
                }
            }
        });

        webView.setContextMenuEnabled(false);
        StackPane pane = new StackPane(webView);
        pane.setStyle("-fx-background-color: white;");
        return pane;
    }

    // ── Navigation ───────────────────────────────────────────────────────────

    private void loadCurrentChapter() {
        Chapter chapter = book.currentChapter();
        if (chapter == null) {
            engine.loadContent("<html><body><p>No content found.</p></body></html>");
            return;
        }
        String url = "file://" + chapter.getAbsolutePath().replace(File.separator, "/");
        engine.load(url);
        updateChapterLabel();
        syncTocSelection(chapter);
    }

    private void navigateToHref(String href) {
        String baseHref = href.contains("#") ? href.substring(0, href.indexOf('#')) : href;
        String fragment  = href.contains("#") ? href.substring(href.indexOf('#') + 1) : "";

        // Find matching chapter
        for (int i = 0; i < book.getChapters().size(); i++) {
            Chapter ch = book.getChapters().get(i);
            if (ch.getHref().endsWith(baseHref) || ch.getAbsolutePath().endsWith(baseHref)) {
                book.setCurrentChapterIndex(i);
                loadCurrentChapter();
                if (!fragment.isEmpty()) {
                    final String frag = fragment;
                    // Scroll to fragment after load
                    engine.getLoadWorker().stateProperty().addListener(new ChangeListener<>() {
                        @Override
                        public void changed(javafx.beans.value.ObservableValue<? extends Worker.State> obs,
                                            Worker.State o, Worker.State n) {
                            if (n == Worker.State.SUCCEEDED) {
                                engine.executeScript(
                                    "var el=document.getElementById('" + frag + "');" +
                                    "if(el) el.scrollIntoView({behavior:'smooth'});");
                                engine.getLoadWorker().stateProperty().removeListener(this);
                            }
                        }
                    });
                }
                return;
            }
        }
    }

    private void updateChapterLabel() {
        Chapter ch = book.currentChapter();
        chapterLabel.setText(ch != null ? ch.getDisplayTitle() : "");
        int total = book.getChapters().size();
        int cur   = book.getCurrentChapterIndex() + 1;
        progressLabel.setText(cur + " / " + total);
    }

    private void syncTocSelection(Chapter chapter) {
        // Walk the TOC tree and select the item matching the current chapter
        syncTocNode(tocTree.getRoot(), chapter);
    }

    private boolean syncTocNode(TreeItem<TocItem> node, Chapter chapter) {
        if (node == null) return false;
        TocItem item = node.getValue();
        if (item != null && !item.getHref().isEmpty()) {
            String base = item.getHref().contains("#")
                ? item.getHref().substring(0, item.getHref().indexOf('#'))
                : item.getHref();
            if (chapter.getHref().endsWith(base)) {
                tocTree.getSelectionModel().select(node);
                return true;
            }
        }
        for (TreeItem<TocItem> child : node.getChildren()) {
            if (syncTocNode(child, chapter)) return true;
        }
        return false;
    }

    // ── CSS injection ─────────────────────────────────────────────────────────

    private void injectReaderCss() {
        String css = prefs.buildReaderCss();
        // Escape for JS string (backslash → \\, newline → \\n, quote → \")
        String escaped = css.replace("\\", "\\\\")
                            .replace("\"", "\\\"")
                            .replace("\n", "\\n");
        String js = """
            (function() {
                var id = '__reader_style__';
                var existing = document.getElementById(id);
                if (existing) existing.remove();
                var s = document.createElement('style');
                s.id = id;
                s.textContent = "%s";
                document.head.appendChild(s);
            })();
            """.formatted(escaped);
        try {
            engine.executeScript(js);
        } catch (Exception ignored) {}
    }

    private void scrollToTop() {
        try {
            engine.executeScript("window.scrollTo(0, 0);");
        } catch (Exception ignored) {}
    }

    // ── Find in page ──────────────────────────────────────────────────────────

    private void findInPage(String text, boolean backwards) {
        if (text == null || text.isBlank()) {
            // Clear highlight
            try { engine.executeScript("window.getSelection().removeAllRanges();"); } catch (Exception ignored) {}
            return;
        }
        String escaped = text.replace("'", "\\'");
        // window.find(text, caseSensitive, backwards, wrap, wholeWord, searchInFrames, showDialog)
        String js = String.format("window.find('%s', false, %s, true, false, true, false);",
            escaped, backwards);
        try {
            engine.executeScript(js);
        } catch (Exception ignored) {}
    }

    // ── Highlight / Annotations ───────────────────────────────────────────────

    private void highlightSelection() {
        try {
            String selected = (String) engine.executeScript("window.getSelection().toString();");
            if (selected == null || selected.isBlank()) {
                showInfo("Select some text first, then click Highlight.");
                return;
            }

            // Ask for color
            ChoiceDialog<String> dialog = new ChoiceDialog<>("Yellow",
                List.of("Yellow", "Green", "Blue", "Pink"));
            dialog.setTitle("Highlight Color");
            dialog.setHeaderText("Choose a highlight color");
            dialog.setContentText("Color:");
            dialog.showAndWait().ifPresent(colorName -> {
                String cssColor = switch (colorName) {
                    case "Green" -> "#86efac";
                    case "Blue"  -> "#93c5fd";
                    case "Pink"  -> "#f9a8d4";
                    default      -> "#fde68a";
                };
                applyHighlightJs(cssColor);
                Annotation annotation = new Annotation(
                    UUID.randomUUID().toString(),
                    Annotation.Type.HIGHLIGHT,
                    book.currentChapter().getHref(),
                    selected
                );
                annotation.setColor(cssColor);
                book.getAnnotations().add(annotation);
                library.saveAnnotations(book);
            });
        } catch (Exception e) {
            System.err.println("Highlight error: " + e.getMessage());
        }
    }

    private void applyHighlightJs(String cssColor) {
        String js = """
            (function() {
                var sel = window.getSelection();
                if (!sel.rangeCount) return;
                var range = sel.getRangeAt(0);
                var mark = document.createElement('mark');
                mark.style.backgroundColor = '%s';
                mark.style.color = 'inherit';
                range.surroundContents(mark);
                sel.removeAllRanges();
            })();
            """.formatted(cssColor);
        try {
            engine.executeScript(js);
        } catch (Exception ignored) {}
    }

    private void showAnnotationsDialog() {
        if (book.getAnnotations().isEmpty()) {
            showInfo("No annotations yet. Select text and click Highlight to add one.");
            return;
        }

        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Annotations & Highlights");
        dialog.setHeaderText(book.getTitle());

        ListView<Annotation> list = new ListView<>(
            FXCollections.observableArrayList(book.getAnnotations()));
        list.setPrefSize(500, 350);
        list.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Annotation item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText("[" + item.getType().name() + "] " + item.getSelectedText());
                    setStyle("-fx-background-color: " + item.getColor() + "33;");
                }
            }
        });

        // Delete selected annotation
        Button deleteBtn = new Button("Delete selected");
        deleteBtn.setOnAction(e -> {
            Annotation selected = list.getSelectionModel().getSelectedItem();
            if (selected != null) {
                book.getAnnotations().remove(selected);
                list.getItems().remove(selected);
                library.saveAnnotations(book);
            }
        });

        VBox content = new VBox(8, list, deleteBtn);
        content.setPadding(new Insets(12));
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.showAndWait();
    }

    // ── Theme ─────────────────────────────────────────────────────────────────

    private void applyRootTheme() {
        boolean dark = "dark".equals(prefs.getTheme());
        root.setStyle("-fx-background-color: " + (dark ? "#0f172a" : "#f8fafc") + ";");
        String tocBg = dark ? "#1e293b" : "#f8fafc";
        root.getChildren().stream()
            .filter(n -> n instanceof SplitPane)
            .map(n -> (SplitPane) n)
            .findFirst()
            .ifPresent(sp -> sp.getItems().stream()
                .filter(n -> n instanceof VBox)
                .map(n -> (VBox) n)
                .findFirst()
                .ifPresent(toc -> toc.setStyle(
                    "-fx-background-color: " + tocBg + ";" +
                    "-fx-border-color: #334155; -fx-border-width: 0 1 0 0;")));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Button iconButton(String label) {
        Button btn = new Button(label);
        btn.setStyle("""
            -fx-background-color: #334155;
            -fx-text-fill: #e2e8f0;
            -fx-background-radius: 6;
            -fx-padding: 5 10;
            -fx-cursor: hand;
            -fx-font-size: 12;
            """);
        btn.setOnMouseEntered(e -> btn.setStyle("""
            -fx-background-color: #475569;
            -fx-text-fill: white;
            -fx-background-radius: 6;
            -fx-padding: 5 10;
            -fx-cursor: hand;
            -fx-font-size: 12;
            """));
        btn.setOnMouseExited(e -> btn.setStyle("""
            -fx-background-color: #334155;
            -fx-text-fill: #e2e8f0;
            -fx-background-radius: 6;
            -fx-padding: 5 10;
            -fx-cursor: hand;
            -fx-font-size: 12;
            """));
        return btn;
    }

    private Separator sep() {
        Separator s = new Separator(Orientation.VERTICAL);
        s.setStyle("-fx-background-color: #475569;");
        return s;
    }

    private void showInfo(String message) {
        new Alert(Alert.AlertType.INFORMATION, message, ButtonType.OK).showAndWait();
    }

    private static class Spacer extends Region {
        Spacer() { HBox.setHgrow(this, Priority.ALWAYS); }
    }
}
