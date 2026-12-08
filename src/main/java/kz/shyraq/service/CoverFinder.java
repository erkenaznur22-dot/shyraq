package kz.shyraq.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kz.shyraq.model.Book;
import kz.shyraq.model.BookCover;
import kz.shyraq.repo.BookRepository;
import kz.shyraq.repo.CoverRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.net.ProxySelector;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * Ищет обложку книги в интернете (Open Library, потом Википедия),
 * если у книги нет своей картинки. Работает в фоне и не мешает сайту.
 */
@Service
public class CoverFinder {
    private static final Logger log = LoggerFactory.getLogger(CoverFinder.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final BookRepository books;
    private final CoverRepository covers;
    private final HttpClient http = HttpClient.newBuilder()
            .proxy(ProxySelector.getDefault())
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(8)).build();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "cover-finder"); t.setDaemon(true); return t;
    });
    /** Книги, для которых уже искали (чтобы не спрашивать интернет снова и снова). */
    private final Set<Long> tried = Collections.synchronizedSet(new HashSet<>());

    public CoverFinder(BookRepository books, CoverRepository covers) {
        this.books = books; this.covers = covers;
    }

    /** При запуске сайта — поискать обложки для всех книг, у которых их нет. */
    @EventListener(ApplicationReadyEvent.class)
    public void onStart() {
        worker.submit(() -> {
            for (Book b : books.findAll()) {
                if (b.getCoverVer() == 0) { find(b.getId()); pause(); }
            }
        });
    }

    /** Поискать обложку для одной книги (в фоне). */
    public void findLater(Long bookId) {
        if (bookId != null) worker.submit(() -> find(bookId));
    }

    private void find(Long id) {
        if (!tried.add(id)) return;
        try {
            Book b = books.findById(id).orElse(null);
            if (b == null || b.getCoverVer() > 0) return;
            byte[] img;
            if (isOurStory(b)) img = demoCover(b.getTitle());   // наши рассказы — свои нарисованные обложки
            else {
                final String title = b.getTitle(), author = b.getAuthor(), lang = b.getLang();
                img = safe(() -> openLibrary(title, author));
                if (img == null) img = safe(() -> wikipedia(title, author, lang));
            }
            if (img == null) { log.info("Обложка не найдена: {}", b.getTitle()); return; }
            CoverImage.Img ci = CoverImage.prepare(img, null);
            if (ci == null) return;
            b = books.findById(id).orElse(null);           // книгу могли изменить, пока искали
            if (b == null || b.getCoverVer() > 0) return;
            covers.save(new BookCover(b.getId(), ci.mime(), ci.data()));
            b.setCoverVer(1);
            books.save(b);
            log.info("Найдена обложка: {}", b.getTitle());
        } catch (Exception e) {
            log.warn("Поиск обложки не удался ({}): {}", id, e.toString());
        }
    }

    private interface Src { byte[] get() throws Exception; }

    /** Один источник не ответил — пробуем следующий. */
    private static byte[] safe(Src src) {
        try { return src.get(); } catch (Exception e) { log.info("Источник обложек недоступен: {}", e.toString()); return null; }
    }

    /** Наши демо-рассказы в интернете не найти. */
    private static boolean isOurStory(Book b) {
        String a = b.getAuthor() == null ? "" : b.getAuthor().toLowerCase(Locale.ROOT);
        return a.contains("шырақ") || a.contains("shyraq");
    }

    private static final Map<String, String> DEMO = Map.of(
            "последний фонарщик", "demo-covers/1.jpg",
            "ақ бораннан кейін", "demo-covers/2.jpg",
            "the library at the edge of the map", "demo-covers/3.jpg");

    private static byte[] demoCover(String title) throws java.io.IOException {
        String f = DEMO.get(norm(title));
        if (f == null) return null;
        try (var in = new org.springframework.core.io.ClassPathResource(f).getInputStream()) { return in.readAllBytes(); }
    }

    /* ---------- Open Library ---------- */

    private byte[] openLibrary(String title, String author) throws Exception {
        String q = "https://openlibrary.org/search.json?limit=10&fields=title,author_name,cover_i&title=" + enc(title)
                + (blank(author) ? "" : "&author=" + enc(author));
        JsonNode docs = getJson(q).path("docs");
        for (JsonNode d : docs) {
            if (!d.has("cover_i") || !matches(title, author, d.path("title").asText(), d.path("author_name"))) continue;
            byte[] img = get("https://covers.openlibrary.org/b/id/" + d.get("cover_i").asText() + "-L.jpg?default=false");
            if (img != null && img.length > 3000) return img;
        }
        return null;
    }

    /* ---------- Википедия (статья о книге с картинкой) ---------- */

    private static final Pattern BOOKISH = Pattern.compile(
            "novel|novella|book|story|poem|роман|повесть|рассказ|книга|поэма|пьеса|кітап|әңгіме|повесі|романы|дастан",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private byte[] wikipedia(String title, String author, String lang) throws Exception {
        LinkedHashSet<String> langs = new LinkedHashSet<>();
        langs.add("kz".equals(lang) ? "kk" : (lang == null || lang.isBlank() ? "en" : lang));
        langs.addAll(List.of("en", "ru", "kk"));
        for (String l : langs) {
            JsonNode pages = getJson("https://" + l + ".wikipedia.org/w/api.php?action=query&format=json&redirects=1"
                    + "&prop=pageimages%7Cdescription&piprop=thumbnail&pithumbsize=600&titles=" + enc(title))
                    .path("query").path("pages");
            for (JsonNode pg : pages) {
                String src = pg.path("thumbnail").path("source").asText("");
                if (pg.has("missing") || src.isEmpty()) continue;
                String desc = pg.path("description").asText("");
                if (!norm(pg.path("title").asText()).startsWith(norm(title))) continue;
                boolean aboutBook = BOOKISH.matcher(desc).find();
                boolean byAuthor = false;
                if (!blank(author)) for (String w : norm(author).split(" ")) if (w.length() >= 4 && norm(desc).contains(w)) byAuthor = true;
                if (!aboutBook && !byAuthor) continue;
                byte[] img = get(src);
                if (img != null && img.length > 3000) return img;
            }
        }
        return null;
    }

    /* ---------- сравнение названий ---------- */

    /** Совпадает ли найденная книга с нашей: название и (если есть) фамилия автора. */
    static boolean matches(String title, String author, String foundTitle, JsonNode foundAuthors) {
        String t = norm(title), ft = norm(foundTitle);
        if (t.length() < 2 || ft.isEmpty()) return false;
        if (!(ft.equals(t) || ft.startsWith(t) || (t.startsWith(ft) && ft.length() >= 6))) return false;
        if (blank(author)) return true;
        StringBuilder fa = new StringBuilder();
        if (foundAuthors != null) foundAuthors.forEach(n -> fa.append(' ').append(norm(n.asText())));
        if (fa.length() == 0) return false;
        for (String w : norm(author).split(" ")) if (w.length() >= 4 && fa.toString().contains(w)) return true;
        return false;
    }

    static String norm(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replace('ё', 'е')
                .replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private JsonNode getJson(String url) throws Exception {
        byte[] b = get(url);
        return b == null ? JSON.createObjectNode() : JSON.readTree(b);
    }

    private byte[] get(String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", "Shyraq-Library/1.0").GET().build();
        HttpResponse<byte[]> r = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
        return r.statusCode() == 200 ? r.body() : null;
    }

    private static void pause() {
        try { Thread.sleep(1500); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
    }
}
