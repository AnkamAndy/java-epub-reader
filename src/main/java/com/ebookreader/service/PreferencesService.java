package com.ebookreader.service;

import java.io.*;
import java.nio.file.*;
import java.util.Properties;

/**
 * Persists reader appearance preferences across sessions.
 *
 * Storage: ~/.epub-reader/preferences.properties
 */
public class PreferencesService {

    private static final Path PREFS_FILE =
        Paths.get(System.getProperty("user.home"), ".epub-reader", "preferences.properties");

    // Defaults
    private String theme      = "light";    // "light" | "dark" | "sepia"
    private String fontFamily = "Georgia, serif";
    private int    fontSize   = 18;         // px
    private double lineHeight = 1.7;
    private int    marginPx   = 60;

    public PreferencesService() {
        load();
    }

    // ── Getters ──────────────────────────────────────────────────────────────

    public String getTheme()      { return theme; }
    public String getFontFamily() { return fontFamily; }
    public int    getFontSize()   { return fontSize; }
    public double getLineHeight() { return lineHeight; }
    public int    getMarginPx()   { return marginPx; }

    // ── Setters (auto-save) ──────────────────────────────────────────────────

    public void setTheme(String theme)           { this.theme = theme; save(); }
    public void setFontFamily(String fontFamily) { this.fontFamily = fontFamily; save(); }
    public void setFontSize(int fontSize)        { this.fontSize = Math.max(8, Math.min(fontSize, 48)); save(); }
    public void setLineHeight(double lh)         { this.lineHeight = lh; save(); }
    public void setMarginPx(int margin)          { this.marginPx = Math.max(0, Math.min(margin, 200)); save(); }

    // ── CSS generation ───────────────────────────────────────────────────────

    /**
     * Returns a CSS block that the reader injects into every chapter document.
     * Uses !important to override the book's own stylesheet while staying
     * non-destructive (we inject, never modify, the EPUB files).
     */
    public String buildReaderCss() {
        String bg, fg, linkColor, selBg;
        switch (theme) {
            case "dark" -> {
                bg = "#1e1e2e"; fg = "#cdd6f4"; linkColor = "#89b4fa"; selBg = "#45475a";
            }
            case "sepia" -> {
                bg = "#f4ecd8"; fg = "#433422"; linkColor = "#7a5c2e"; selBg = "#d5c5a1";
            }
            default -> {  // light
                bg = "#ffffff"; fg = "#1a1a1a"; linkColor = "#1a60c8"; selBg = "#b3d4fc";
            }
        }

        return String.format("""
            html, body {
                background-color: %s !important;
                color: %s !important;
                font-family: %s !important;
                font-size: %dpx !important;
                line-height: %.2f !important;
                margin: 0 !important;
                padding: %dpx !important;
                max-width: 800px !important;
                margin-left: auto !important;
                margin-right: auto !important;
            }
            a { color: %s !important; }
            p, div, span, li, td, th {
                color: %s !important;
                font-family: %s !important;
                font-size: %dpx !important;
            }
            h1, h2, h3, h4, h5, h6 {
                color: %s !important;
                font-family: %s !important;
            }
            img { max-width: 100%% !important; height: auto !important; }
            ::selection { background: %s !important; }
            """,
            bg, fg, fontFamily, fontSize, lineHeight, marginPx,
            linkColor, fg, fontFamily, fontSize,
            fg, fontFamily, selBg
        );
    }

    // ── Persistence ──────────────────────────────────────────────────────────

    private void save() {
        Properties p = new Properties();
        p.setProperty("theme",      theme);
        p.setProperty("fontFamily", fontFamily);
        p.setProperty("fontSize",   String.valueOf(fontSize));
        p.setProperty("lineHeight", String.valueOf(lineHeight));
        p.setProperty("marginPx",   String.valueOf(marginPx));
        try (OutputStream os = new FileOutputStream(PREFS_FILE.toFile())) {
            p.store(os, "EBook Reader Preferences");
        } catch (IOException e) {
            System.err.println("Could not save preferences: " + e.getMessage());
        }
    }

    private void load() {
        if (!PREFS_FILE.toFile().exists()) return;
        Properties p = new Properties();
        try (InputStream is = new FileInputStream(PREFS_FILE.toFile())) {
            p.load(is);
            theme      = p.getProperty("theme",      theme);
            fontFamily = p.getProperty("fontFamily", fontFamily);
            fontSize   = Integer.parseInt(p.getProperty("fontSize",   String.valueOf(fontSize)));
            lineHeight = Double.parseDouble(p.getProperty("lineHeight", String.valueOf(lineHeight)));
            marginPx   = Integer.parseInt(p.getProperty("marginPx",   String.valueOf(marginPx)));
        } catch (Exception e) {
            System.err.println("Could not load preferences: " + e.getMessage());
        }
    }
}
