package kz.shyraq.model;

import jakarta.persistence.*;
import java.time.Instant;

/** Где читатель остановился в книге: номер главы и позиция внутри главы (0..1). */
@Entity
@Table(name = "progress", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "book_id"}))
public class Progress {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long userId;
    private Long bookId;
    private int chapter;
    private double pos;
    private Instant updatedAt = Instant.now();

    public Progress() {}
    public Progress(Long userId, Long bookId) { this.userId = userId; this.bookId = bookId; }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Long getBookId() { return bookId; }
    public int getChapter() { return chapter; }
    public void setChapter(int chapter) { this.chapter = chapter; }
    public double getPos() { return pos; }
    public void setPos(double pos) { this.pos = pos; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
