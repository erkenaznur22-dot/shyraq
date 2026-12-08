package kz.shyraq.web;

import kz.shyraq.model.Book;
import kz.shyraq.model.Progress;
import kz.shyraq.model.SavedWord;
import kz.shyraq.model.User;

import java.util.LinkedHashMap;
import java.util.Map;

/** Что именно отдаём в браузер (без паролей и лишнего). */
public final class Views {
    private Views() {}

    public static Map<String, Object> user(User u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("name", u.getDisplayName());
        m.put("email", u.getEmail());
        m.put("phone", u.getPhone());
        m.put("role", u.getRole().name());
        m.put("blocked", u.isBlocked());
        m.put("createdAt", u.getCreatedAt());
        m.put("lastSeenAt", u.getLastSeenAt());
        return m;
    }

    public static Map<String, Object> book(Book b, Progress p, String ownerName) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", b.getId());
        m.put("title", b.getTitle());
        m.put("author", b.getAuthor());
        m.put("lang", b.getLang());
        m.put("genre", b.getGenre());
        m.put("desc", b.getDescription());
        m.put("chapterCount", b.getChapterCount());
        m.put("wordCount", b.getWordCount());
        m.put("status", b.getStatus().name());
        m.put("rejectReason", b.getRejectReason());
        m.put("ownerId", b.getOwnerId());
        m.put("ownerName", ownerName);
        m.put("createdAt", b.getCreatedAt());
        m.put("cover", b.getCoverVer() > 0 ? "/api/books/" + b.getId() + "/cover?v=" + b.getCoverVer() : null);
        if (p != null) m.put("progress", Map.of("ch", p.getChapter(), "pos", p.getPos(), "at", p.getUpdatedAt()));
        return m;
    }

    public static Map<String, Object> word(SavedWord w) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", w.getId());
        m.put("bookId", w.getBookId());
        m.put("word", w.getWord());
        m.put("lemma", w.getLemma());
        m.put("translation", w.getTranslation());
        m.put("meaning", w.getMeaning());
        m.put("ctx", w.getContext());
        m.put("tg", w.getTarget());
        m.put("known", w.getKnown());
        m.put("at", w.getCreatedAt());
        return m;
    }
}
