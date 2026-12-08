package kz.shyraq.model;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Книга. Текст хранится в поле content как JSON: [{"t":"Глава 1","p":["абзац", ...]}, ...].
 * Книги читателей сначала получают статус PENDING и видны только автору загрузки,
 * пока администратор не проверит их (APPROVED — в общем каталоге, REJECTED — с причиной).
 */
@Entity
@Table(name = "books")
public class Book {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;
    private String author;
    @Column(length = 5)
    private String lang;
    private String genre;
    @Column(length = 2000)
    private String description;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)   // H2: CLOB, PostgreSQL: text
    @Column(nullable = false)
    private String content;

    private int chapterCount;
    private int wordCount;

    /** Кто загрузил книгу (null — книга добавлена при установке). */
    private Long ownerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private BookStatus status = BookStatus.PENDING;

    @Column(length = 500)
    private String rejectReason;
    private Long reviewedBy;
    private Instant reviewedAt;

    private Instant createdAt = Instant.now();

    /** Номер версии обложки: 0 — обложки нет (рисуется сама), больше 0 — есть картинка. */
    @Column(nullable = false, columnDefinition = "INT DEFAULT 0")
    private int coverVer;

    public int getCoverVer() { return coverVer; }
    public void setCoverVer(int coverVer) { this.coverVer = coverVer; }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }
    public String getLang() { return lang; }
    public void setLang(String lang) { this.lang = lang; }
    public String getGenre() { return genre; }
    public void setGenre(String genre) { this.genre = genre; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public int getChapterCount() { return chapterCount; }
    public void setChapterCount(int chapterCount) { this.chapterCount = chapterCount; }
    public int getWordCount() { return wordCount; }
    public void setWordCount(int wordCount) { this.wordCount = wordCount; }
    public Long getOwnerId() { return ownerId; }
    public void setOwnerId(Long ownerId) { this.ownerId = ownerId; }
    public BookStatus getStatus() { return status; }
    public void setStatus(BookStatus status) { this.status = status; }
    public String getRejectReason() { return rejectReason; }
    public void setRejectReason(String rejectReason) { this.rejectReason = rejectReason; }
    public Long getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(Long reviewedBy) { this.reviewedBy = reviewedBy; }
    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
