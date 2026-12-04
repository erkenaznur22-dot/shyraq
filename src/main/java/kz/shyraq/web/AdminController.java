package kz.shyraq.web;

import jakarta.servlet.http.HttpSession;
import kz.shyraq.model.*;
import kz.shyraq.repo.*;
import kz.shyraq.service.BookService;
import kz.shyraq.service.TranslateService;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/** Админка: обзор, пользователи, проверка книг. Все методы только для администратора. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final UserRepository users;
    private final BookRepository books;
    private final ProgressRepository progress;
    private final WordRepository words;
    private final ReadingDayRepository days;
    private final BookService bookService;
    private final TranslateService translator;
    private final Auth auth;

    public AdminController(UserRepository users, BookRepository books, ProgressRepository progress, WordRepository words,
                           ReadingDayRepository days, BookService bookService, TranslateService translator, Auth auth) {
        this.users = users; this.books = books; this.progress = progress; this.words = words; this.days = days;
        this.bookService = bookService; this.translator = translator; this.auth = auth;
    }

    /** Цифры для первой страницы админки. */
    @GetMapping("/overview")
    public Map<String, Object> overview(HttpSession s) {
        auth.admin(s);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("users", users.count());
        m.put("admins", users.countByRole(Role.ADMIN));
        m.put("books", books.countByStatus(BookStatus.APPROVED));
        m.put("pending", books.countByStatus(BookStatus.PENDING));
        m.put("rejected", books.countByStatus(BookStatus.REJECTED));
        m.put("words", words.count());
        m.put("minutesToday", days.secondsOn(LocalDate.now()) / 60);
        m.put("minutesTotal", days.totalSeconds() / 60);
        m.put("ai", translator.aiEnabled());
        List<Map<String, Object>> recent = new ArrayList<>();
        for (User u : users.findAllByOrderByCreatedAtDesc().stream().limit(5).toList()) recent.add(Views.user(u));
        m.put("recentUsers", recent);
        return m;
    }

    /* ---------- пользователи ---------- */

    @GetMapping("/users")
    public List<Map<String, Object>> listUsers(HttpSession s) {
        auth.admin(s);
        List<Map<String, Object>> out = new ArrayList<>();
        for (User u : users.findAllByOrderByCreatedAtDesc()) {
            Map<String, Object> m = Views.user(u);
            m.put("books", books.countByOwnerId(u.getId()));
            m.put("words", words.countByUserId(u.getId()));
            out.add(m);
        }
        return out;
    }

    public record UserPatch(String role, Boolean blocked, String name) {}

    @PatchMapping("/users/{id}")
    public Map<String, Object> patchUser(@PathVariable Long id, @RequestBody UserPatch r, HttpSession s) {
        User me = auth.admin(s);
        User u = users.findById(id).orElseThrow(ApiException::notFound);
        if (u.getId().equals(me.getId()) && (r.blocked() != null || r.role() != null))
            throw ApiException.bad("self", "Нельзя менять роль или блокировать самого себя");
        if (r.role() != null) u.setRole(Role.valueOf(r.role()));
        if (r.blocked() != null) u.setBlocked(r.blocked());
        if (r.name() != null && !r.name().isBlank()) u.setDisplayName(BookController.limit(r.name().trim(), 80));
        users.save(u);
        return Views.user(u);
    }

    @DeleteMapping("/users/{id}")
    public Map<String, Object> deleteUser(@PathVariable Long id, HttpSession s) {
        User me = auth.admin(s);
        if (id.equals(me.getId())) throw ApiException.bad("self", "Нельзя удалить самого себя");
        User u = users.findById(id).orElseThrow(ApiException::notFound);
        // книги пользователя остаются в библиотеке, но без автора загрузки
        for (Book b : books.findByOwnerId(id)) { b.setOwnerId(null); books.save(b); }
        progress.deleteByUserId(id);
        words.deleteByUserId(id);
        days.deleteByUserId(id);
        users.delete(u);
        return Map.of("ok", true);
    }

    /* ---------- книги и проверка ---------- */

    @GetMapping("/books")
    public List<Map<String, Object>> listBooks(@RequestParam(value = "status", required = false) String status, HttpSession s) {
        auth.admin(s);
        Map<Long, String> names = new HashMap<>();
        List<Book> list = status == null || status.isBlank()
                ? books.findAllByOrderByCreatedAtDesc()
                : books.findByStatusOrderByCreatedAtAsc(BookStatus.valueOf(status));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Book b : list) {
            String owner = b.getOwnerId() == null ? null
                    : names.computeIfAbsent(b.getOwnerId(), oid -> users.findById(oid).map(User::getDisplayName).orElse("—"));
            Map<String, Object> m = Views.book(b, null, owner);
            m.put("readers", progress.countByBookId(b.getId()));
            out.add(m);
        }
        return out;
    }

    /** Книга с текстом, чтобы администратор мог её прочитать перед публикацией. */
    @GetMapping("/books/{id}")
    public Map<String, Object> getBook(@PathVariable Long id, HttpSession s) {
        auth.admin(s);
        Book b = books.findById(id).orElseThrow(ApiException::notFound);
        String owner = b.getOwnerId() == null ? null : users.findById(b.getOwnerId()).map(User::getDisplayName).orElse("—");
        Map<String, Object> m = Views.book(b, null, owner);
        m.put("chapters", bookService.chapters(b));
        return m;
    }

    @PostMapping("/books/{id}/approve")
    public Map<String, Object> approve(@PathVariable Long id, HttpSession s) {
        User me = auth.admin(s);
        Book b = books.findById(id).orElseThrow(ApiException::notFound);
        b.setStatus(BookStatus.APPROVED);
        b.setRejectReason(null);
        b.setReviewedBy(me.getId());
        b.setReviewedAt(Instant.now());
        books.save(b);
        return Views.book(b, null, null);
    }

    public record RejectReq(String reason) {}

    @PostMapping("/books/{id}/reject")
    public Map<String, Object> reject(@PathVariable Long id, @RequestBody RejectReq r, HttpSession s) {
        User me = auth.admin(s);
        Book b = books.findById(id).orElseThrow(ApiException::notFound);
        b.setStatus(BookStatus.REJECTED);
        b.setRejectReason(BookController.limit(r.reason() == null || r.reason().isBlank() ? "Без причины" : r.reason().trim(), 500));
        b.setReviewedBy(me.getId());
        b.setReviewedAt(Instant.now());
        books.save(b);
        return Views.book(b, null, null);
    }

    public record BookPatch(String title, String author, String desc, String genre, String lang) {}

    @PatchMapping("/books/{id}")
    public Map<String, Object> patchBook(@PathVariable Long id, @RequestBody BookPatch r, HttpSession s) {
        auth.admin(s);
        Book b = books.findById(id).orElseThrow(ApiException::notFound);
        if (r.title() != null && !r.title().isBlank()) b.setTitle(BookController.limit(r.title().trim(), 250));
        if (r.author() != null) b.setAuthor(BookController.limit(r.author().trim(), 250));
        if (r.desc() != null) b.setDescription(BookController.limit(r.desc().trim(), 2000));
        if (r.genre() != null) b.setGenre(BookController.limit(r.genre().trim(), 100));
        if (r.lang() != null && List.of("ru", "kz", "en").contains(r.lang())) b.setLang(r.lang());
        books.save(b);
        return Views.book(b, null, null);
    }
}
