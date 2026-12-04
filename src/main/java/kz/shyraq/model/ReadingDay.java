package kz.shyraq.model;

import jakarta.persistence.*;
import java.time.LocalDate;

/** Сколько секунд читатель читал в конкретный день (для цели дня и серии дней). */
@Entity
@Table(name = "reading_days", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "read_date"}))
public class ReadingDay {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long userId;
    @Column(name = "read_date")
    private LocalDate day;
    private int seconds;

    public ReadingDay() {}
    public ReadingDay(Long userId, LocalDate day) { this.userId = userId; this.day = day; }

    public Long getUserId() { return userId; }
    public LocalDate getDay() { return day; }
    public int getSeconds() { return seconds; }
    public void setSeconds(int seconds) { this.seconds = seconds; }
}
