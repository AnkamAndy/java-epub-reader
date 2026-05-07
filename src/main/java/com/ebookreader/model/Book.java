package com.ebookreader.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents a parsed EPUB book with all metadata, spine chapters, and TOC.
 */
public class Book {

    private final String epubPath;
    private String title = "Unknown Title";
    private String author = "Unknown Author";
    private String publisher = "";
    private String description = "";
    private String language = "en";
    private String coverImagePath = "";   // absolute path inside extractedDir
    private String extractedDir = "";     // temp dir where this EPUB was unpacked
    private String opfBasePath = "";      // directory inside ZIP where content.opf lives

    private final List<Chapter> chapters = new ArrayList<>();
    private final List<TocItem> tocItems = new ArrayList<>();
    private final List<Annotation> annotations = new ArrayList<>();

    private int currentChapterIndex = 0;

    public Book(String epubPath) {
        this.epubPath = epubPath;
    }

    // ── Spine navigation ────────────────────────────────────────────────────

    public Chapter currentChapter() {
        if (chapters.isEmpty()) return null;
        return chapters.get(currentChapterIndex);
    }

    public boolean hasNextChapter() {
        return currentChapterIndex < chapters.size() - 1;
    }

    public boolean hasPrevChapter() {
        return currentChapterIndex > 0;
    }

    public Chapter nextChapter() {
        if (hasNextChapter()) currentChapterIndex++;
        return currentChapter();
    }

    public Chapter prevChapter() {
        if (hasPrevChapter()) currentChapterIndex--;
        return currentChapter();
    }

    public void goToChapterByHref(String href) {
        for (int i = 0; i < chapters.size(); i++) {
            String chapterHref = chapters.get(i).getHref();
            // strip any fragment (#section-id)
            String base = href.contains("#") ? href.substring(0, href.indexOf('#')) : href;
            if (chapterHref.endsWith(base) || chapterHref.equals(base)) {
                currentChapterIndex = i;
                return;
            }
        }
    }

    // ── Getters & setters ───────────────────────────────────────────────────

    public String getEpubPath() { return epubPath; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }

    public String getPublisher() { return publisher; }
    public void setPublisher(String publisher) { this.publisher = publisher; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }

    public String getCoverImagePath() { return coverImagePath; }
    public void setCoverImagePath(String coverImagePath) { this.coverImagePath = coverImagePath; }

    public String getExtractedDir() { return extractedDir; }
    public void setExtractedDir(String extractedDir) { this.extractedDir = extractedDir; }

    public String getOpfBasePath() { return opfBasePath; }
    public void setOpfBasePath(String opfBasePath) { this.opfBasePath = opfBasePath; }

    public List<Chapter> getChapters() { return chapters; }
    public List<TocItem> getTocItems() { return tocItems; }
    public List<Annotation> getAnnotations() { return annotations; }

    public int getCurrentChapterIndex() { return currentChapterIndex; }
    public void setCurrentChapterIndex(int idx) { this.currentChapterIndex = idx; }

    @Override
    public String toString() {
        return title + " by " + author;
    }
}
