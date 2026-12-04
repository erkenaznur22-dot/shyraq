package kz.shyraq.repo;

import kz.shyraq.model.Book;
import kz.shyraq.model.BookStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;

public interface BookRepository extends JpaRepository<Book, Long> {
    /** Каталог для читателя: все опубликованные + свои книги в любом статусе. */
    @Query("select b from Book b where b.status = kz.shyraq.model.BookStatus.APPROVED or b.ownerId = ?1 order by b.createdAt desc")
    List<Book> visibleTo(Long userId);
    List<Book> findAllByOrderByCreatedAtDesc();
    List<Book> findByStatusOrderByCreatedAtAsc(BookStatus status);
    List<Book> findByOwnerId(Long ownerId);
    long countByStatus(BookStatus status);
    long countByOwnerId(Long ownerId);
}
