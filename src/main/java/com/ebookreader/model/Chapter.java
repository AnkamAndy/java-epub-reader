package com.ebookreader.model;

/**
 * One spine item (reading-order document) from the EPUB manifest.
 */
public class Chapter {

    private final String id;    // manifest item id
    private String title = "";  // from TOC, may be empty for non-nav spine items
    private final String href;  // path relative to opfBasePath
    private final String absolutePath; // full filesystem path after extraction

    public Chapter(String id, String href, String absolutePath) {
        this.id = id;
        this.href = href;
        this.absolutePath = absolutePath;
    }

    public String getId() { return id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getHref() { return href; }

    public String getAbsolutePath() { return absolutePath; }

    /** User-friendly label: title if present, otherwise the filename. */
    public String getDisplayTitle() {
        if (title != null && !title.isBlank()) return title;
        String name = href.contains("/") ? href.substring(href.lastIndexOf('/') + 1) : href;
        return name.replaceFirst("[.][^.]+$", ""); // strip extension
    }

    @Override
    public String toString() {
        return getDisplayTitle();
    }
}
