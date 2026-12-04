package kz.shyraq.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import kz.shyraq.model.*;
import kz.shyraq.repo.BookRepository;
import kz.shyraq.repo.UserRepository;
import kz.shyraq.web.AuthController;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.List;

/** При первом запуске создаёт администратора и три демо-книги. */
@Component
public class DataSeeder implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository users;
    private final BookRepository books;
    private final BookService bookService;

    @Value("${shyraq.admin.email}") private String adminEmail;
    @Value("${shyraq.admin.password}") private String adminPassword;

    public DataSeeder(UserRepository users, BookRepository books, BookService bookService) {
        this.users = users; this.books = books; this.bookService = bookService;
    }

    record DemoBook(String title, String author, String lang, String genre, String desc, List<Chapter> chapters) {}

    @Override
    public void run(String... args) throws Exception {
        if (users.countByRole(Role.ADMIN) == 0) {
            User a = new User();
            a.setEmail(adminEmail);
            a.setDisplayName("Администратор");
            a.setPasswordHash(AuthController.BCRYPT.encode(adminPassword));
            a.setRole(Role.ADMIN);
            users.save(a);
            log.info("Создан администратор: {} (пароль из application.properties, поменяйте его)", adminEmail);
        }
        if (books.count() == 0) {
            try (InputStream in = new ClassPathResource("demo-books.json").getInputStream()) {
                List<DemoBook> demo = new ObjectMapper().readValue(in, new TypeReference<>() {});
                for (DemoBook d : demo) {
                    Book b = new Book();
                    b.setTitle(d.title()); b.setAuthor(d.author()); b.setLang(d.lang());
                    b.setGenre(d.genre()); b.setDescription(d.desc());
                    b.setStatus(BookStatus.APPROVED);
                    bookService.setChapters(b, d.chapters());
                    books.save(b);
                }
                log.info("Добавлены демо-книги: {}", demo.size());
            }
        }
        log.info("Шырақ запущен: откройте http://localhost:8080 , админка: http://localhost:8080/admin.html");
    }
}
