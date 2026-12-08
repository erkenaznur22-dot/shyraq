package kz.shyraq;

import org.springframework.boot.SpringApplication;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Точка входа: запускает веб-сервер «Шырақ» на http://localhost:8080 */
@SpringBootApplication
public class ShyraqApplication {
    public static void main(String[] args) {
        usePostgresIfGiven(System.getenv("DATABASE_URL"));
        SpringApplication.run(ShyraqApplication.class, args);
    }

    /**
     * Если задана переменная DATABASE_URL (postgresql://user:pass@host/db) — книги хранятся
     * в постоянной базе PostgreSQL (например, бесплатный Neon). Иначе — в файле H2 рядом с программой.
     */
    static void usePostgresIfGiven(String url) {
        if (url == null || url.isBlank()) {
            System.out.println("[Шырақ] DATABASE_URL не задана — база H2 (временная на Render)");
            return;
        }
        // строку могли скопировать вместе с «psql '...'» или кавычками — берём только сам адрес
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("postgres(ql)?://[^\\s'\"]+", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(url);
        if (!m.find()) { System.out.println("[Шырақ] DATABASE_URL не похожа на postgresql://... — база H2"); return; }
        URI u = URI.create(m.group().replaceFirst("(?i)^postgres(ql)?://", "http://"));
        String[] cred = u.getRawUserInfo() == null ? new String[0] : u.getRawUserInfo().split(":", 2);
        String query = u.getRawQuery() == null ? "sslmode=require" : u.getRawQuery().replaceAll("&?channel_binding=[a-z]+", "").replaceFirst("^&", "");
        System.setProperty("spring.datasource.url", "jdbc:postgresql://" + u.getHost()
                + (u.getPort() > 0 ? ":" + u.getPort() : "") + u.getRawPath() + "?" + query);
        if (cred.length > 0) System.setProperty("spring.datasource.username", URLDecoder.decode(cred[0], StandardCharsets.UTF_8));
        if (cred.length > 1) System.setProperty("spring.datasource.password", URLDecoder.decode(cred[1], StandardCharsets.UTF_8));
        System.setProperty("spring.datasource.hikari.maximum-pool-size", "5");
        System.setProperty("spring.h2.console.enabled", "false");
        System.out.println("[Шырақ] DATABASE_URL найдена — база PostgreSQL на " + u.getHost());
    }
}
