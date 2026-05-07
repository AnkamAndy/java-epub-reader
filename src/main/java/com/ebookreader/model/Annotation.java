package com.ebookreader.model;

import java.time.Instant;

/**
 * A user annotation: a text highlight, note, or bookmark anchored to content.
 */
public class Annotation {

    public enum Type { HIGHLIGHT, NOTE, BOOKMARK }

    private final String id;
    private final Type type;
    private final String chapterHref;   // identifies the chapter document
    private final String selectedText;  // the highlighted/selected text
    private String note = "";           // optional user note
    private String color = "#FFD700";  // highlight color (HIGHLIGHT type)
    private final long createdAt;

    public Annotation(String id, Type type, String chapterHref, String selectedText) {
        this.id = id;
        this.type = type;
        this.chapterHref = chapterHref;
        this.selectedText = selectedText;
        this.createdAt = Instant.now().toEpochMilli();
    }

    public String getId() { return id; }
    public Type getType() { return type; }
    public String getChapterHref() { return chapterHref; }
    public String getSelectedText() { return selectedText; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }
    public long getCreatedAt() { return createdAt; }

    /** Serialize to a single line for properties file storage. */
    public String serialize() {
        return String.join("|",
            id,
            type.name(),
            chapterHref,
            selectedText.replace("|", "\\|").replace("\n", "\\n"),
            note.replace("|", "\\|").replace("\n", "\\n"),
            color,
            String.valueOf(createdAt)
        );
    }

    /** Deserialize from a single line written by serialize(). */
    public static Annotation deserialize(String line) {
        String[] parts = line.split("(?<!\\\\)\\|", -1);
        if (parts.length < 7) return null;
        Annotation a = new Annotation(
            parts[0],
            Type.valueOf(parts[1]),
            parts[2],
            parts[3].replace("\\|", "|").replace("\\n", "\n")
        );
        a.setNote(parts[4].replace("\\|", "|").replace("\\n", "\n"));
        a.setColor(parts[5]);
        return a;
    }
}
