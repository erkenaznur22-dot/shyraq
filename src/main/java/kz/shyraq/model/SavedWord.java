package kz.shyraq.model;

import jakarta.persistence.*;
import java.time.Instant;

/** Слово или фраза, которую читатель сохранил в свой словарь. */
@Entity
@Table(name = "words")
public class SavedWord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long userId;
    private Long bookId;
    @Column(nullable = false, length = 300)
    private String word;
    @Column(length = 300)
    private String lemma;
    @Column(length = 500)
    private String translation;
    @Column(length = 2000)
    private String meaning;
    @Column(length = 2000)
    private String context;
    @Column(length = 5)
    private String target;
    private int known; // сколько раз отмечено «Знаю» в карточках
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public Long getBookId() { return bookId; }
    public void setBookId(Long bookId) { this.bookId = bookId; }
    public String getWord() { return word; }
    public void setWord(String word) { this.word = word; }
    public String getLemma() { return lemma; }
    public void setLemma(String lemma) { this.lemma = lemma; }
    public String getTranslation() { return translation; }
    public void setTranslation(String translation) { this.translation = translation; }
    public String getMeaning() { return meaning; }
    public void setMeaning(String meaning) { this.meaning = meaning; }
    public String getContext() { return context; }
    public void setContext(String context) { this.context = context; }
    public String getTarget() { return target; }
    public void setTarget(String target) { this.target = target; }
    public int getKnown() { return known; }
    public void setKnown(int known) { this.known = known; }
    public Instant getCreatedAt() { return createdAt; }
}
