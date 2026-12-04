package kz.shyraq;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Точка входа: запускает веб-сервер «Шырақ» на http://localhost:8080 */
@SpringBootApplication
public class ShyraqApplication {
    public static void main(String[] args) {
        SpringApplication.run(ShyraqApplication.class, args);
    }
}
