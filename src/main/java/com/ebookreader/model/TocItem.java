package com.ebookreader.model;

import java.util.ArrayList;
import java.util.List;

/**
 * One entry in the EPUB table of contents (from NCX navPoint or nav.xhtml li).
 */
public class TocItem {

    private final String title;
    private final String href;       // relative to opfBasePath, may include #fragment
    private final int depth;
    private final List<TocItem> children = new ArrayList<>();

    public TocItem(String title, String href, int depth) {
        this.title = title;
        this.href = href;
        this.depth = depth;
    }

    public String getTitle() { return title; }
    public String getHref() { return href; }
    public int getDepth() { return depth; }
    public List<TocItem> getChildren() { return children; }

    public void addChild(TocItem child) {
        children.add(child);
    }

    @Override
    public String toString() {
        return title;
    }
}
