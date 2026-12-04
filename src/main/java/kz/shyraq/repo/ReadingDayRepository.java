package kz.shyraq.repo;

import kz.shyraq.model.ReadingDay;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ReadingDayRepository extends JpaRepository<ReadingDay, Long> {
    Optional<ReadingDay> findByUserIdAndDay(Long userId, LocalDate day);
    List<ReadingDay> findByUserIdAndDayAfter(Long userId, LocalDate after);
    @Query("select coalesce(sum(r.seconds),0) from ReadingDay r")
    long totalSeconds();
    @Query("select coalesce(sum(r.seconds),0) from ReadingDay r where r.day = ?1")
    long secondsOn(LocalDate day);
    @Transactional void deleteByUserId(Long userId);
}
