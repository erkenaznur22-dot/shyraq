package kz.shyraq.web;

import jakarta.servlet.http.HttpSession;
import kz.shyraq.model.*;
import kz.shyraq.repo.*;
import kz.shyraq.service.TranslateService;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/** Всё личное у читателя: прогресс, минуты чтения, словарь и перевод. */
@RestController
@RequestMapping("/api")
public class ReaderController {
    private final ProgressRepository progress;
    private final ReadingDayRepository days;
    private final WordRepository words;
    private final BookRepository books;
    private final BookController bookController;
    private final TranslateService translator;
    private final Auth auth;

    public ReaderController(ProgressRepository progress, ReadingDayRepository days, WordRepository words, BookRepository books,
                            BookController bookController, TranslateService translator, Auth auth) {
        this.progress = progress; this.days = days; this.words = words; this.books = books;
        this.bookController = bookController; this.translator = translator; this.auth = auth;
    }

    /* ---------- прогресс ---------- */

    public record ProgressReq(int ch, double pos) {}

    @PutMapping("/progress/{bookId}")
    public Map<String, Object> saveProgress(@PathVariable Long bookId, @RequestBody ProgressReq r, HttpSession s) {
        User u = auth.user(s);
        Book b = bookController.canSee(bookId, u);
        Progress p = progress.findByUserIdAndBookId(u.getId(), bookId).orElseGet(() -> new Progress(u.getId(), bookId));
        p.setChapter(Math.max(0, Math.min(b.getChapterCount() - 1, r.ch())));
        p.setPos(Math.max(0, Math.min(1, r.pos())));
        p.setUpdatedAt(Instant.now());
        progress.save(p);
        return Map.of("ok", true);
    }

    /* ---------- минуты чтения ---------- */

    public record TickReq(int seconds) {}

    /** Браузер присылает раз в 30 секунд, сколько секунд читатель читал. */
    @PostMapping("/me/tick")
    public Map<String, Object> tick(@RequestBody TickReq r, HttpSession s) {
        User u = auth.user(s);
        int sec = Math.max(0, Math.min(60, r.seconds()));
        LocalDate today = LocalDate.now();
        ReadingDay d = days.findByUserIdAndDay(u.getId(), today).orElseGet(() -> new ReadingDay(u.getId(), today));
        d.setSeconds(d.getSeconds() + sec);
        days.save(d);
        return Map.of("ok", true);
    }

    /** Цифры для главной: минуты сегодня, дни подряд, слова, последняя книга. */
    @GetMapping("/me/stats")
    public Map<String, Object> stats(HttpSession s) {
        User u = auth.user(s);
        LocalDate today = LocalDate.now();
        Map<LocalDate, Integer> byDay = new HashMap<>();
        for (ReadingDay d : days.findByUserIdAndDayAfter(u.getId(), today.minusDays(400))) byDay.put(d.getDay(), d.getSeconds());
        int streak = 0;
        LocalDate d = byDay.getOrDefault(today, 0) >= 60 ? today : today.minusDays(1);
        while (byDay.getOrDefault(d, 0) >= 60) { streak++; d = d.minusDays(1); }
        List<Integer> week = new ArrayList<>();
        for (int i = 6; i >= 0; i--) week.add(byDay.getOrDefault(today.minusDays(i), 0) / 60);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("minutesToday", byDay.getOrDefault(today, 0) / 60);
        m.put("streak", streak);
        m.put("week", week);
        m.put("words", words.countByUserId(u.getId()));
        m.put("lastBookId", progress.findByUserIdOrderByUpdatedAtDesc(u.getId()).stream()
                .map(Progress::getBookId).filter(books::existsById).findFirst().orElse(null));
        return m;
    }

    /* ---------- словарь ---------- */

    @GetMapping("/words")
    public List<Map<String, Object>> listWords(HttpSession s) {
        User u = auth.user(s);
        Map<Long, String> titles = new HashMap<>();
        List<Map<String, Object>> out = new ArrayList<>();
        for (SavedWord w : words.findByUserIdOrderByCreatedAtDesc(u.getId())) {
            Map<String, Object> m = Views.word(w);
            m.put("bookTitle", titles.computeIfAbsent(w.getBookId(), id -> books.findById(id).map(Book::getTitle).orElse("")));
            out.add(m);
        }
        return out;
    }

    public record WordReq(Long bookId, String word, String lemma, String translation, String meaning, String ctx, String tg) {}

    @PostMapping("/words")
    public Map<String, Object> addWord(@RequestBody WordReq r, HttpSession s) {
        User u = auth.user(s);
        if (r.word() == null || r.word().isBlank()) throw ApiException.bad("empty", "Пустое слово");
        SavedWord w = new SavedWord();
        w.setUserId(u.getId());
        w.setBookId(r.bookId());
        w.setWord(BookController.limit(r.word().trim(), 300));
        w.setLemma(BookController.limit(r.lemma(), 300));
        w.setTranslation(BookController.limit(r.translation(), 500));
        w.setMeaning(BookController.limit(r.meaning(), 2000));
        w.setContext(BookController.limit(r.ctx(), 2000));
        w.setTarget(r.tg());
        words.save(w);
        return Views.word(w);
    }

    @PostMapping("/words/{id}/known")
    public Map<String, Object> known(@PathVariable Long id, HttpSession s) {
        SavedWord w = ownWord(id, s);
        w.setKnown(w.getKnown() + 1);
        words.save(w);
        return Views.word(w);
    }

    @DeleteMapping("/words/{id}")
    public Map<String, Object> deleteWord(@PathVariable Long id, HttpSession s) {
        words.delete(ownWord(id, s));
        return Map.of("ok", true);
    }

    private SavedWord ownWord(Long id, HttpSession s) {
        User u = auth.user(s);
        SavedWord w = words.findById(id).orElseThrow(ApiException::notFound);
        if (!Objects.equals(w.getUserId(), u.getId())) throw ApiException.notFound();
        return w;
    }

    /* ---------- перевод ---------- */

    public record TranslateReq(String word, String ctx, String from, String to, String book) {}

    @PostMapping("/translate")
    public Map<String, Object> translate(@RequestBody TranslateReq r, HttpSession s) throws Exception {
        auth.user(s);
        if (r.word() == null || r.word().isBlank() || r.word().length() > 300) throw ApiException.bad("bad_word", "Выделите слово или короткую фразу");
        String ctx = r.ctx() == null ? "" : BookController.limit(r.ctx(), 400);
        return translator.translate(r.word().trim(), ctx, r.from(), r.to(), r.book() == null ? "" : r.book());
    }
}
