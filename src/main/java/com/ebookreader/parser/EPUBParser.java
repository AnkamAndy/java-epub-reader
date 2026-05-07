package com.ebookreader.parser;

import com.ebookreader.model.Book;
import com.ebookreader.model.Chapter;
import com.ebookreader.model.TocItem;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Parses EPUB 2 and EPUB 3 files into a {@link Book} model.
 *
 * Flow:
 *  1. Extract the EPUB ZIP to a temp directory (preserving internal paths).
 *  2. Read META-INF/container.xml to locate the OPF package document.
 *  3. Parse the OPF: metadata → manifest → spine.
 *  4. Parse NCX (EPUB 2) or nav.xhtml (EPUB 3) for the table of contents.
 *  5. Detect the cover image from the manifest or metadata.
 */
public class EPUBParser {

    // ── Public API ───────────────────────────────────────────────────────────

    /**
     * Parse an EPUB file and return a fully populated {@link Book}.
     *
     * @param epubPath absolute path to the .epub file
     * @throws IOException if the file cannot be read or is malformed
     */
    public Book parse(String epubPath) throws IOException {
        Book book = new Book(epubPath);

        String extractedDir = extractToTemp(epubPath);
        book.setExtractedDir(extractedDir);

        String opfPath = findOpfPath(extractedDir);
        if (opfPath == null) {
            throw new IOException("Could not locate OPF package document in: " + epubPath);
        }

        // opfBasePath = directory containing content.opf (used to resolve relative hrefs)
        Path opfFile = Paths.get(opfPath);
        String opfBasePath = opfFile.getParent() != null
            ? opfFile.getParent().toString() + File.separator
            : extractedDir + File.separator;
        book.setOpfBasePath(opfBasePath);

        // manifest: id -> absolute path
        Map<String, String> manifest = new LinkedHashMap<>();
        // manifest: id -> media-type
        Map<String, String> mediaTypes = new LinkedHashMap<>();

        parseOpf(opfPath, opfBasePath, book, manifest, mediaTypes);
        parseToc(opfBasePath, book, manifest, mediaTypes);
        detectCover(opfBasePath, book, manifest, mediaTypes);

        return book;
    }

    // ── Step 1: Extract ZIP ──────────────────────────────────────────────────

    private String extractToTemp(String epubPath) throws IOException {
        String bookName = Paths.get(epubPath).getFileName().toString()
            .replaceAll("[^a-zA-Z0-9._-]", "_");
        Path tempDir = Paths.get(System.getProperty("java.io.tmpdir"), "epub-reader", bookName);
        Files.createDirectories(tempDir);

        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(epubPath))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                Path entryPath = tempDir.resolve(entry.getName()).normalize();
                if (!entryPath.startsWith(tempDir)) {
                    // Guard against zip-slip
                    throw new IOException("Zip slip detected: " + entry.getName());
                }
                if (entry.isDirectory()) {
                    Files.createDirectories(entryPath);
                } else {
                    Files.createDirectories(entryPath.getParent());
                    try (OutputStream os = new FileOutputStream(entryPath.toFile())) {
                        zis.transferTo(os);
                    }
                }
                zis.closeEntry();
            }
        }
        return tempDir.toString();
    }

    // ── Step 2: Find OPF via container.xml ──────────────────────────────────

    private String findOpfPath(String extractedDir) {
        Path containerXml = Paths.get(extractedDir, "META-INF", "container.xml");
        if (!containerXml.toFile().exists()) return null;

        try {
            Document doc = parseXml(containerXml.toString());
            NodeList rootfiles = doc.getElementsByTagNameNS("*", "rootfile");
            for (int i = 0; i < rootfiles.getLength(); i++) {
                Element rf = (Element) rootfiles.item(i);
                String mediaType = rf.getAttribute("media-type");
                if ("application/oebps-package+xml".equals(mediaType)) {
                    String fullPath = rf.getAttribute("full-path");
                    return Paths.get(extractedDir, fullPath).toString();
                }
            }
            // Fallback: take first rootfile regardless of media-type
            if (rootfiles.getLength() > 0) {
                String fullPath = ((Element) rootfiles.item(0)).getAttribute("full-path");
                return Paths.get(extractedDir, fullPath).toString();
            }
        } catch (Exception e) {
            System.err.println("Warning: could not parse container.xml – " + e.getMessage());
        }
        return null;
    }

    // ── Step 3: Parse OPF (metadata + manifest + spine) ─────────────────────

    private void parseOpf(String opfPath, String opfBasePath, Book book,
                          Map<String, String> manifest, Map<String, String> mediaTypes)
        throws IOException {

        Document doc;
        try {
            doc = parseXml(opfPath);
        } catch (Exception e) {
            throw new IOException("Failed to parse OPF at " + opfPath, e);
        }

        parseMetadata(doc, book);

        // Build manifest: id -> absolute path
        NodeList items = doc.getElementsByTagNameNS("*", "item");
        for (int i = 0; i < items.getLength(); i++) {
            Element item = (Element) items.item(i);
            String id = item.getAttribute("id");
            String href = decodeHref(item.getAttribute("href"));
            String mediaType = item.getAttribute("media-type");
            String absPath = Paths.get(opfBasePath, href).normalize().toString();
            manifest.put(id, absPath);
            mediaTypes.put(id, mediaType);
        }

        // Build spine from itemrefs
        NodeList itemrefs = doc.getElementsByTagNameNS("*", "itemref");
        for (int i = 0; i < itemrefs.getLength(); i++) {
            Element ref = (Element) itemrefs.item(i);
            String idref = ref.getAttribute("idref");
            String linear = ref.getAttribute("linear");
            if ("no".equalsIgnoreCase(linear)) continue; // skip non-linear items

            String absPath = manifest.get(idref);
            if (absPath == null) continue;

            // Compute href relative to opfBasePath for display
            String relHref = Paths.get(opfBasePath).relativize(Paths.get(absPath)).toString();
            Chapter chapter = new Chapter(idref, relHref, absPath);
            book.getChapters().add(chapter);
        }
    }

    private void parseMetadata(Document doc, Book book) {
        book.setTitle(firstText(doc, "dc:title", "title"));
        book.setAuthor(firstText(doc, "dc:creator", "creator"));
        book.setPublisher(firstText(doc, "dc:publisher", "publisher"));
        book.setDescription(firstText(doc, "dc:description", "description"));
        book.setLanguage(firstText(doc, "dc:language", "language"));
        if (book.getLanguage().isEmpty()) book.setLanguage("en");
    }

    /** Find the first text content of a qualified or local element name. */
    private String firstText(Document doc, String qName, String localName) {
        NodeList nl = doc.getElementsByTagNameNS("*", localName);
        if (nl.getLength() > 0) {
            String text = nl.item(0).getTextContent();
            if (text != null && !text.isBlank()) return text.trim();
        }
        // Fallback: try with dc: prefix if present in document as an attribute
        nl = doc.getElementsByTagName(qName);
        if (nl.getLength() > 0) {
            String text = nl.item(0).getTextContent();
            if (text != null && !text.isBlank()) return text.trim();
        }
        return "";
    }

    // ── Step 4: Parse TOC (NCX or nav.xhtml) ────────────────────────────────

    private void parseToc(String opfBasePath, Book book,
                          Map<String, String> manifest, Map<String, String> mediaTypes) {
        // Prefer EPUB 3 nav document
        for (Map.Entry<String, String> e : mediaTypes.entrySet()) {
            if ("application/xhtml+xml".equals(e.getValue())) {
                String path = manifest.get(e.getKey());
                if (path != null && isNavDocument(path)) {
                    parseNavXhtml(path, opfBasePath, book);
                    return;
                }
            }
        }
        // Fallback: EPUB 2 NCX
        for (Map.Entry<String, String> e : mediaTypes.entrySet()) {
            if ("application/x-dtbncx+xml".equals(e.getValue())) {
                String path = manifest.get(e.getKey());
                if (path != null) {
                    parseNcx(path, opfBasePath, book);
                    return;
                }
            }
        }
    }

    private boolean isNavDocument(String path) {
        try {
            String content = Files.readString(Paths.get(path));
            return content.contains("epub:type=\"toc\"") || content.contains("epub:type='toc'");
        } catch (IOException e) {
            return false;
        }
    }

    // EPUB 3 nav.xhtml
    private void parseNavXhtml(String navPath, String opfBasePath, Book book) {
        try {
            Document doc = parseXml(navPath);
            // Find <nav epub:type="toc">
            NodeList navs = doc.getElementsByTagNameNS("*", "nav");
            for (int i = 0; i < navs.getLength(); i++) {
                Element nav = (Element) navs.item(i);
                String epubType = nav.getAttribute("epub:type");
                if ("toc".equals(epubType)) {
                    NodeList ols = nav.getElementsByTagNameNS("*", "ol");
                    if (ols.getLength() > 0) {
                        parseNavOl((Element) ols.item(0), opfBasePath, book.getTocItems(), 0);
                    }
                    break;
                }
            }
            labelChaptersFromToc(book);
        } catch (Exception e) {
            System.err.println("Warning: could not parse nav.xhtml – " + e.getMessage());
        }
    }

    private void parseNavOl(Element ol, String opfBasePath, List<TocItem> items, int depth) {
        NodeList children = ol.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() != Node.ELEMENT_NODE) continue;
            Element li = (Element) child;
            if (!"li".equalsIgnoreCase(li.getLocalName())) continue;

            String title = "";
            String href = "";

            NodeList links = li.getElementsByTagNameNS("*", "a");
            if (links.getLength() > 0) {
                Element a = (Element) links.item(0);
                title = a.getTextContent().trim();
                href = decodeHref(a.getAttribute("href"));
            } else {
                // <span> without link
                NodeList spans = li.getElementsByTagNameNS("*", "span");
                if (spans.getLength() > 0) title = spans.item(0).getTextContent().trim();
            }

            TocItem item = new TocItem(title, href, depth);
            items.add(item);

            // Recurse into nested <ol>
            NodeList nestedOl = li.getElementsByTagNameNS("*", "ol");
            if (nestedOl.getLength() > 0) {
                parseNavOl((Element) nestedOl.item(0), opfBasePath, item.getChildren(), depth + 1);
            }
        }
    }

    // EPUB 2 toc.ncx
    private void parseNcx(String ncxPath, String opfBasePath, Book book) {
        try {
            Document doc = parseXml(ncxPath);
            NodeList navPoints = doc.getElementsByTagNameNS("*", "navPoint");
            // Build a flat list; track nesting by playOrder
            Map<String, TocItem> byId = new LinkedHashMap<>();
            Map<String, String> parentIds = new HashMap<>();

            for (int i = 0; i < navPoints.getLength(); i++) {
                Element np = (Element) navPoints.item(i);
                String id = np.getAttribute("id");

                // Label text
                NodeList texts = np.getElementsByTagNameNS("*", "text");
                String title = texts.getLength() > 0 ? texts.item(0).getTextContent().trim() : "";

                // Content src
                NodeList contents = np.getElementsByTagNameNS("*", "content");
                String src = contents.getLength() > 0
                    ? decodeHref(((Element) contents.item(0)).getAttribute("src"))
                    : "";

                // Depth
                int depth = 0;
                Node parent = np.getParentNode();
                while (parent != null) {
                    if (parent.getNodeType() == Node.ELEMENT_NODE
                        && "navPoint".equalsIgnoreCase(((Element) parent).getLocalName())) {
                        depth++;
                        String parentId = ((Element) parent).getAttribute("id");
                        parentIds.put(id, parentId);
                    }
                    parent = parent.getParentNode();
                }

                TocItem item = new TocItem(title, src, depth);
                byId.put(id, item);
            }

            // Assemble tree
            for (Map.Entry<String, TocItem> e : byId.entrySet()) {
                String parentId = parentIds.get(e.getKey());
                if (parentId != null && byId.containsKey(parentId)) {
                    byId.get(parentId).addChild(e.getValue());
                } else {
                    book.getTocItems().add(e.getValue());
                }
            }

            labelChaptersFromToc(book);
        } catch (Exception e) {
            System.err.println("Warning: could not parse NCX – " + e.getMessage());
        }
    }

    /** Annotate chapters with their TOC title, if a matching TOC href is found. */
    private void labelChaptersFromToc(Book book) {
        List<TocItem> flat = flattenToc(book.getTocItems());
        for (Chapter chapter : book.getChapters()) {
            for (TocItem item : flat) {
                String tocBase = item.getHref().contains("#")
                    ? item.getHref().substring(0, item.getHref().indexOf('#'))
                    : item.getHref();
                if (chapter.getHref().endsWith(tocBase) || chapter.getHref().equals(tocBase)) {
                    if (chapter.getTitle().isBlank()) {
                        chapter.setTitle(item.getTitle());
                    }
                    break;
                }
            }
        }
    }

    private List<TocItem> flattenToc(List<TocItem> items) {
        List<TocItem> flat = new ArrayList<>();
        for (TocItem item : items) {
            flat.add(item);
            flat.addAll(flattenToc(item.getChildren()));
        }
        return flat;
    }

    // ── Step 5: Detect cover image ───────────────────────────────────────────

    private void detectCover(String opfBasePath, Book book,
                              Map<String, String> manifest, Map<String, String> mediaTypes) {
        // EPUB 3: item with properties="cover-image"
        // Already handled if we read properties from manifest – try by id conventions
        for (String id : new String[]{"cover-image", "cover_image", "cover", "CoverImage"}) {
            String path = manifest.get(id);
            if (path != null && isImageFile(path)) {
                book.setCoverImagePath(path);
                return;
            }
        }
        // Fallback: first image in manifest with "cover" in its id
        for (Map.Entry<String, String> e : manifest.entrySet()) {
            if (e.getKey().toLowerCase().contains("cover") && isImageFile(e.getValue())) {
                book.setCoverImagePath(e.getValue());
                return;
            }
        }
        // Last resort: first image file in manifest
        for (Map.Entry<String, String> e : mediaTypes.entrySet()) {
            if (e.getValue().startsWith("image/")) {
                book.setCoverImagePath(manifest.get(e.getKey()));
                return;
            }
        }
    }

    private boolean isImageFile(String path) {
        String lower = path.toLowerCase();
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg")
            || lower.endsWith(".png") || lower.endsWith(".gif")
            || lower.endsWith(".webp");
    }

    // ── XML helpers ──────────────────────────────────────────────────────────

    private Document parseXml(String path) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        // Disable external entity resolution to prevent XXE
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", false);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setAttribute("http://xml.org/sax/features/use-locator2", false);
        DocumentBuilder builder = factory.newDocumentBuilder();
        // Suppress "Could not find grammar" warnings
        builder.setErrorHandler(null);
        return builder.parse(new File(path));
    }

    private String decodeHref(String href) {
        // Basic URL decode for spaces and common characters
        return href.replace("%20", " ").replace("%23", "#").replace("%26", "&");
    }
}
