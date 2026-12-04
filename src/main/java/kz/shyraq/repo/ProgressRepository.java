package kz.shyraq.repo;

import kz.shyraq.model.Progress;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;

public interface ProgressRepository extends JpaRepository<Progress, Long> {
    Optional<Progress> findByUserIdAndBookId(Long userId, Long bookId);
    List<Progress> findByUserIdOrderByUpdatedAtDesc(Long userId);
    long countByBookId(Long bookId);
    @Transactional void deleteByBookId(Long bookId);
    @Transactional void deleteByUserId(Long userId);
}
