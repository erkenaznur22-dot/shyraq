package kz.shyraq.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import kz.shyraq.model.Book;
import org.springframework.stereotype.Service;

import java.util.List;

/** Преобразует главы в JSON для базы и обратно, считает слова. */
@Service
public class BookService {
    private final ObjectMapper json = new ObjectMapper();

    public void setChapters(Book b, List<Chapter> chapters) {
        try {
            b.setContent(json.writeValueAsString(chapters));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        b.setChapterCount(chapters.size());
        int words = 0;
        for (Chapter c : chapters) for (String p : c.p) words += p.split("\\s+").length;
        b.setWordCount(words);
    }

    public List<Chapter> chapters(Book b) {
        try {
            return json.readValue(b.getContent(), new TypeReference<List<Chapter>>() {});
        } catch (Exception e) {
            return List.of();
        }
    }
}
