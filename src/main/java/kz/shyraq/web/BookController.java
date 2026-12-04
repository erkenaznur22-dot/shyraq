package kz.shyraq.web;

import jakarta.servlet.http.HttpSession;
import kz.shyraq.model.*;
import kz.shyraq.repo.*;
import kz.shyraq.service.BookParser;
import kz.shyraq.service.BookService;
import kz.shyraq.service.ParsedBook;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;

/**
 * Книги для читателя: каталог, чтение, загрузка своей книги (уходит на проверку админу).
 */
@RestController
@RequestMapping("/api/books")
public class BookController {
    private final BookRepository books;
    private final ProgressRepository progress;
    private final WordRepository words;
    private final UserRepository users;
    private final BookParser parser;
    private final BookService bookService;
    private final Auth auth;

    public BookController(BookRepository books, ProgressRepository progress, WordRepository words, UserRepository users,
                          BookParser parser, BookService bookService, Auth auth) {
        this.books = books; this.progress = progress; this.words = words; this.users = users;
        this.parser = parser; this.bookService = bookService; this.auth = auth;
    }

    /** Каталог: опубликованные книги и свои (в том числе на проверке). */
    @GetMapping
    public List<Map<String, Object>> list(HttpSession s) {
        User u = auth.user(s);
        Map<Long, Progress> mine = new HashMap<>();
        for (Progress p : progress.findByUserIdOrderByUpdatedAtDesc(u.getId())) mine.put(p.getBookId(), p);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Book b : books.visibleTo(u.getId())) out.add(Views.book(b, mine.get(b.getId()), null));
        return out;
    }

    /** Одна книга с текстом. Неопубликованную видит только тот, кто загрузил, и администратор. */
    @GetMapping("/{id}")
    public Map<String, Object> get(@PathVariable Long id, HttpSession s) {
        User u = auth.user(s);
        Book b = canSee(id, u);
        Map<String, Object> m = Views.book(b, progress.findByUserIdAndBookId(u.getId(), id).orElse(null), null);
        m.put("chapters", bookService.chapters(b));
        return m;
    }

    Book canSee(Long id, User u) {
        Book b = books.findById(id).orElseThrow(ApiException::notFound);
        boolean visible = b.getStatus() == BookStatus.APPROVED || Objects.equals(b.getOwnerId(), u.getId()) || u.isAdmin();
        if (!visible) throw ApiException.notFound();
        return b;
    }

    /** Загрузка файла книги. Java разбирает TXT/FB2/EPUB/HTML на главы. */
    @PostMapping("/upload")
    public Map<String, Object> upload(@RequestParam("file") MultipartFile file,
                                      @RequestParam(value = "title", required = false) String title,
                                      @RequestParam(value = "author", required = false) String author,
                                      @RequestParam(value = "desc", required = false) String desc,
                                      HttpSession s) {
        User u = auth.user(s);
        if (file.isEmpty()) throw ApiException.bad("empty", "Файл пустой");
        ParsedBook pb;
        try {
            pb = parser.parse(file.getOriginalFilename(), file.getBytes());
        } catch (IOException e) {
            throw ApiException.bad("bad_file", "Не удалось прочитать файл: " + e.getMessage());
        }
        Book b = new Book();
        b.setTitle(limit(blankTo(title, pb.title), 250));
        b.setAuthor(limit(blankTo(author, pb.author), 250));
        b.setDescription(limit(desc, 2000));
        b.setLang(pb.lang);
        b.setOwnerId(u.getId());
        // книги администратора публикуются сразу, остальные ждут проверки
        b.setStatus(u.isAdmin() ? BookStatus.APPROVED : BookStatus.PENDING);
        if (u.isAdmin()) { b.setReviewedBy(u.getId()); b.setReviewedAt(java.time.Instant.now()); }
        bookService.setChapters(b, pb.chapters);
        books.save(b);
        return Views.book(b, null, u.getDisplayName());
    }

    /** Удалить свою книгу (или любую — администратору). */
    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable Long id, HttpSession s) {
        User u = auth.user(s);
        Book b = books.findById(id).orElseThrow(ApiException::notFound);
        if (!u.isAdmin() && !Objects.equals(b.getOwnerId(), u.getId())) throw ApiException.forbidden();
        progress.deleteByBookId(id);
        words.deleteByBookId(id);
        books.delete(b);
        return Map.of("ok", true);
    }

    static String blankTo(String a, String b) { return a == null || a.isBlank() ? b : a.trim(); }
    static String limit(String s, int n) { return s == null ? null : (s.length() > n ? s.substring(0, n) : s); }
}
