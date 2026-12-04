package kz.shyraq.repo;

import kz.shyraq.model.SavedWord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

public interface WordRepository extends JpaRepository<SavedWord, Long> {
    List<SavedWord> findByUserIdOrderByCreatedAtDesc(Long userId);
    long countByUserId(Long userId);
    @Transactional void deleteByUserId(Long userId);
    @Transactional void deleteByBookId(Long bookId);
}
