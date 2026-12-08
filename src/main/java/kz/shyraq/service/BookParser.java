package kz.shyraq.service;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Service;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Разбирает файлы книг: TXT, FB2, EPUB, HTML.
 * Делит текст на главы и абзацы и определяет язык (русский, казахский, английский).
 */
@Service
public class BookParser {

    /** Строка похожа на заголовок главы. */
    private static final Pattern HEAD = Pattern.compile(
            "^(глава|часть|бөлім|тарау|chapter|part|пролог|эпилог|prologue|epilogue|[IVXLC]+\\.?|\\d{1,3}\\.?)(\\s|$)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final int MAX_PARAS = 120;

    public ParsedBook parse(String fileName, byte[] data) throws IOException {
        String name = fileName == null ? "book" : fileName;
        String ext = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "";
        String baseName = name.replaceAll("\\.[^.]+$", "").replace('_', ' ').trim();

        ParsedBook book;
        if (ext.equals("epub")) {
            book = fromEpub(data);
        } else {
            String text = decode(data);
            if (ext.equals("fb2") || text.substring(0, Math.min(500, text.length())).contains("<FictionBook")) {
                book = fromFb2(data);
            } else if (ext.equals("html") || ext.equals("htm")) {
                Document doc = Jsoup.parse(text);
                book = new ParsedBook();
                book.title = doc.title();
                book.chapters = htmlToChapters(doc);
            } else {
                book = fromText(text);
            }
        }
        if (book.title == null || book.title.isBlank()) book.title = baseName;
        finish(book);
        if (book.chapters.isEmpty()) throw new IOException("В файле не найден текст");
        return book;
    }

    /* ---------- TXT ---------- */

    /** Пробует UTF-8, а если текст «сломался» — Windows-1251 (старые русские файлы). */
    String decode(byte[] data) {
        try {
            CharsetDecoder dec = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            return stripBom(dec.decode(ByteBuffer.wrap(data)).toString());
        } catch (CharacterCodingException e) {
            return new String(data, Charset.forName("windows-1251"));
        }
    }

    private static String stripBom(String s) { return s.startsWith("﻿") ? s.substring(1) : s; }

    ParsedBook fromText(String text) {
        String[] lines = text.replace("\r", "").split("\n", -1);
        long indentedCount = Arrays.stream(lines).filter(l -> l.matches("^\\s{2,}\\S.*")).count();
        boolean indented = indentedCount > lines.length * 0.2;

        List<String> paras = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String raw : lines) {
            String l = raw.stripTrailing();
            if (l.isBlank()) { flush(paras, cur); continue; }
            String t = l.trim();
            if (t.length() < 70 && HEAD.matcher(t).find()) {   // заголовок главы — отдельной строкой
                flush(paras, cur);
                paras.add(t);
                continue;
            }
            if (indented && l.matches("^\\s{2,}\\S.*")) flush(paras, cur);
            if (cur.length() > 0) cur.append(' ');
            cur.append(l.trim());
        }
        flush(paras, cur);

        ParsedBook book = new ParsedBook();
        Chapter ch = new Chapter("");
        for (String p : paras) {
            String s = clean(p);
            if (s.isEmpty()) continue;
            if (s.length() < 70 && HEAD.matcher(s).find()) {
                if (!ch.p.isEmpty()) book.chapters.add(ch);
                ch = new Chapter(s);
            } else ch.p.add(s);
        }
        if (!ch.p.isEmpty()) book.chapters.add(ch);
        return book;
    }

    private static void flush(List<String> paras, StringBuilder cur) {
        if (cur.length() > 0) { paras.add(cur.toString()); cur.setLength(0); }
    }

    /* ---------- FB2 ---------- */

    ParsedBook fromFb2(byte[] data) throws IOException {
        org.w3c.dom.Document x = parseXml(data);
        ParsedBook book = new ParsedBook();
        org.w3c.dom.Element ti = first(x.getDocumentElement(), "title-info");
        if (ti != null) {
            org.w3c.dom.Element bt = first(ti, "book-title");
            if (bt != null) book.title = clean(bt.getTextContent());
            org.w3c.dom.Element a = first(ti, "author");
            if (a != null) {
                String fn = text(first(a, "first-name")), ln = text(first(a, "last-name"));
                book.author = (fn + " " + ln).trim();
            }
        }
        try { fb2Cover(x, ti, book); } catch (Exception ignored) { }
        NodeList bodies = x.getElementsByTagNameNS("*", "body");
        for (int i = 0; i < bodies.getLength(); i++) {
            org.w3c.dom.Element body = (org.w3c.dom.Element) bodies.item(i);
            if ("notes".equals(body.getAttribute("name"))) continue;
            walkSection(body, "", book.chapters);
        }
        return book;
    }

    /** В FB2 обложка — это <coverpage><image l:href="#id"/>, а сама картинка лежит в <binary id="id"> в base64. */
    private void fb2Cover(org.w3c.dom.Document x, org.w3c.dom.Element ti, ParsedBook book) {
        if (ti == null) return;
        org.w3c.dom.Element cp = first(ti, "coverpage");
        if (cp == null) return;
        org.w3c.dom.Element img = first(cp, "image");
        if (img == null) return;
        String href = "";
        org.w3c.dom.NamedNodeMap at = img.getAttributes();
        for (int i = 0; i < at.getLength(); i++) {
            Node a = at.item(i);
            String n = a.getLocalName() != null ? a.getLocalName() : a.getNodeName();
            if (n.equals("href") || n.endsWith(":href")) href = a.getNodeValue();
        }
        String id = href.startsWith("#") ? href.substring(1) : href;
        NodeList bins = x.getElementsByTagNameNS("*", "binary");
        for (int i = 0; i < bins.getLength(); i++) {
            org.w3c.dom.Element b = (org.w3c.dom.Element) bins.item(i);
            if (id.equals(b.getAttribute("id"))) {
                book.cover = java.util.Base64.getMimeDecoder().decode(b.getTextContent().trim());
                book.coverMime = b.getAttribute("content-type");
                return;
            }
        }
    }

    private void walkSection(org.w3c.dom.Element sec, String prefix, List<Chapter> out) {
        String title = "";
        List<String> paras = new ArrayList<>();
        List<org.w3c.dom.Element> subs = new ArrayList<>();
        for (Node n = sec.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (!(n instanceof org.w3c.dom.Element el)) continue;
            switch (el.getLocalName() == null ? el.getNodeName() : el.getLocalName()) {
                case "title" -> title = clean(el.getTextContent());
                case "section" -> subs.add(el);
                case "p", "subtitle" -> add(paras, el.getTextContent());
                case "poem", "cite", "epigraph" -> {
                    NodeList vs = el.getElementsByTagNameNS("*", "v");
                    NodeList ps = el.getElementsByTagNameNS("*", "p");
                    for (int i = 0; i < ps.getLength(); i++) add(paras, ps.item(i).getTextContent());
                    for (int i = 0; i < vs.getLength(); i++) add(paras, vs.item(i).getTextContent());
                }
                default -> { }
            }
        }
        String full = prefix.isEmpty() ? title : (title.isEmpty() ? prefix : prefix + ". " + title);
        if (!paras.isEmpty() || subs.isEmpty()) out.add(new Chapter(full, paras));
        for (int i = 0; i < subs.size(); i++) {
            // заголовок части без своего текста переносим на первую подглаву
            walkSection(subs.get(i), (i == 0 && paras.isEmpty()) ? full : "", out);
        }
    }

    /* ---------- EPUB (это zip-архив с HTML-файлами) ---------- */

    ParsedBook fromEpub(byte[] data) throws IOException {
        Map<String, byte[]> files = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                if (!e.isDirectory()) files.put(e.getName(), readAll(zip));
            }
        }
        byte[] container = files.get("META-INF/container.xml");
        if (container == null) throw new IOException("Это не EPUB");
        org.w3c.dom.Document c = parseXml(container);
        String opfPath = ((org.w3c.dom.Element) c.getElementsByTagNameNS("*", "rootfile").item(0)).getAttribute("full-path");
        String base = opfPath.contains("/") ? opfPath.substring(0, opfPath.lastIndexOf('/') + 1) : "";
        org.w3c.dom.Document opf = parseXml(files.get(opfPath));

        ParsedBook book = new ParsedBook();
        book.title = clean(text(firstNS(opf, "title")));
        book.author = clean(text(firstNS(opf, "creator")));

        Map<String, String> items = new HashMap<>();
        NodeList it = opf.getElementsByTagNameNS("*", "item");
        for (int i = 0; i < it.getLength(); i++) {
            org.w3c.dom.Element el = (org.w3c.dom.Element) it.item(i);
            items.put(el.getAttribute("id"), el.getAttribute("href"));
        }
        try { epubCover(opf, it, files, base, book); } catch (Exception ignored) { }
        NodeList spine = opf.getElementsByTagNameNS("*", "itemref");
        for (int i = 0; i < spine.getLength(); i++) {
            String href = items.get(((org.w3c.dom.Element) spine.item(i)).getAttribute("idref"));
            if (href == null) continue;
            String path = base + href.split("#")[0];
            byte[] html = files.get(path);
            if (html == null) html = files.get(URLDecoder.decode(path, StandardCharsets.UTF_8));
            if (html == null) continue;
            book.chapters.addAll(htmlToChapters(Jsoup.parse(new String(html, StandardCharsets.UTF_8))));
        }
        return book;
    }

    /** Ищем обложку EPUB: properties="cover-image" (EPUB 3), <meta name="cover"> (EPUB 2) или картинку со словом cover. */
    private void epubCover(org.w3c.dom.Document opf, NodeList it, Map<String, byte[]> files, String base, ParsedBook book) {
        String href = null, mime = null;
        String metaId = null;
        NodeList metas = opf.getElementsByTagNameNS("*", "meta");
        for (int i = 0; i < metas.getLength(); i++) {
            org.w3c.dom.Element m = (org.w3c.dom.Element) metas.item(i);
            if ("cover".equals(m.getAttribute("name"))) metaId = m.getAttribute("content");
        }
        org.w3c.dom.Element byName = null;
        for (int i = 0; i < it.getLength(); i++) {
            org.w3c.dom.Element el = (org.w3c.dom.Element) it.item(i);
            String mt = el.getAttribute("media-type");
            if (!mt.startsWith("image/")) continue;
            if (el.getAttribute("properties").contains("cover-image") || el.getAttribute("id").equals(metaId)) {
                href = el.getAttribute("href"); mime = mt; break;
            }
            if (byName == null && (el.getAttribute("id") + el.getAttribute("href")).toLowerCase().contains("cover")) byName = el;
        }
        if (href == null && byName != null) { href = byName.getAttribute("href"); mime = byName.getAttribute("media-type"); }
        if (href == null) return;
        String path = base + href;
        byte[] img = files.get(path);
        if (img == null) img = files.get(URLDecoder.decode(path, StandardCharsets.UTF_8));
        if (img == null) img = files.get(java.nio.file.Paths.get(path).normalize().toString().replace('\\', '/'));
        if (img != null) { book.cover = img; book.coverMime = mime; }
    }

    /** Из HTML берём заголовки h1-h3 как главы, а p/div/li — как абзацы. */
    List<Chapter> htmlToChapters(Document doc) {
        List<Chapter> out = new ArrayList<>();
        Chapter ch = new Chapter("");
        for (Element n : doc.body().select("h1,h2,h3,p,div,li,blockquote")) {
            if (n.tagName().equals("div") && n.children().is("p,div,h1,h2,h3")) continue;
            if (n.parents().stream().anyMatch(e -> e.is("p,li"))) continue; // уже взяли как часть родителя
            String s = clean(n.text());
            if (s.isEmpty()) continue;
            if (n.tagName().matches("h[1-3]")) {
                if (!ch.p.isEmpty()) out.add(ch);
                ch = new Chapter(s);
            } else ch.p.add(s);
        }
        if (!ch.p.isEmpty()) out.add(ch);
        return out;
    }

    /* ---------- общее ---------- */

    /** Длинные главы режем на части по 100 абзацев, пустым главам даём номер, определяем язык. */
    void finish(ParsedBook book) {
        List<Chapter> out = new ArrayList<>();
        for (Chapter c : book.chapters) {
            if (c.p.isEmpty()) continue;
            String t = c.t == null ? "" : c.t;
            if (c.p.size() <= MAX_PARAS) { out.add(new Chapter(t, c.p)); continue; }
            for (int k = 0; k < c.p.size(); k += 100) {
                String part = k == 0 ? t : t + " (" + (k / 100 + 1) + ")";
                out.add(new Chapter(part, new ArrayList<>(c.p.subList(k, Math.min(c.p.size(), k + 100)))));
            }
        }
        for (int i = 0; i < out.size(); i++) if (out.get(i).t.isBlank()) out.get(i).t = "§ " + (i + 1);
        book.chapters = out;
        StringBuilder sample = new StringBuilder();
        for (Chapter c : out) { for (String p : c.p) { sample.append(p).append(' '); if (sample.length() > 20000) break; } if (sample.length() > 20000) break; }
        book.lang = detectLang(sample.toString());
    }

    /** Казахский — по буквам ә ғ қ ң ө ұ ү һ і; иначе кириллица → русский, латиница → английский. */
    public static String detectLang(String s) {
        int kz = 0, cyr = 0, lat = 0;
        for (int i = 0; i < Math.min(s.length(), 20000); i++) {
            char ch = Character.toLowerCase(s.charAt(i));
            if ("әғқңөұүһі".indexOf(ch) >= 0) kz++;
            else if (ch >= 'а' && ch <= 'я' || ch == 'ё') cyr++;
            else if (ch >= 'a' && ch <= 'z') lat++;
        }
        if (kz > 30 || (cyr > 0 && (double) kz / cyr > 0.02)) return "kz";
        return cyr >= lat ? "ru" : "en";
    }

    static String clean(String s) {
        return s == null ? "" : s.replace(' ', ' ').replaceAll("[ \\t\\r\\n]+", " ").trim();
    }

    private static void add(List<String> list, String s) { String c = clean(s); if (!c.isEmpty()) list.add(c); }

    private static org.w3c.dom.Document parseXml(byte[] data) throws IOException {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            // защита от XXE: внешние сущности в файлах книг запрещены
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature("http://xml.org/sax/features/external-general-entities", false);
            f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            f.setExpandEntityReferences(false);
            return f.newDocumentBuilder().parse(new ByteArrayInputStream(data));
        } catch (Exception e) {
            throw new IOException("Не удалось прочитать XML: " + e.getMessage(), e);
        }
    }

    private static org.w3c.dom.Element first(org.w3c.dom.Element parent, String local) {
        if (parent == null) return null;
        NodeList l = parent.getElementsByTagNameNS("*", local);
        return l.getLength() > 0 ? (org.w3c.dom.Element) l.item(0) : null;
    }

    private static org.w3c.dom.Element firstNS(org.w3c.dom.Document d, String local) {
        NodeList l = d.getElementsByTagNameNS("*", local);
        return l.getLength() > 0 ? (org.w3c.dom.Element) l.item(0) : null;
    }

    private static String text(org.w3c.dom.Element e) { return e == null ? "" : e.getTextContent().trim(); }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        in.transferTo(out);
        return out.toByteArray();
    }

    /** Используется для проверки заголовков в тестах. */
    static boolean looksLikeHeading(String s) { Matcher m = HEAD.matcher(s); return s.length() < 70 && m.find(); }
}
