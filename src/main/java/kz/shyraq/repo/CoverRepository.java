package kz.shyraq.repo;

import kz.shyraq.model.BookCover;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CoverRepository extends JpaRepository<BookCover, Long> {
}
