package kz.shyraq.model;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.*;

/** Картинка обложки книги. Лежит отдельно от книги, чтобы список книг грузился быстро. */
@Entity
@Table(name = "book_covers")
public class BookCover {
    @Id
    private Long bookId;

    @Column(length = 40, nullable = false)
    private String mime;

    @JdbcTypeCode(SqlTypes.LONG32VARBINARY)   // H2: BLOB, PostgreSQL: bytea
    @Column(nullable = false)
    private byte[] data;

    public BookCover() {}
    public BookCover(Long bookId, String mime, byte[] data) { this.bookId = bookId; this.mime = mime; this.data = data; }

    public Long getBookId() { return bookId; }
    public String getMime() { return mime; }
    public void setMime(String mime) { this.mime = mime; }
    public byte[] getData() { return data; }
    public void setData(byte[] data) { this.data = data; }
}
