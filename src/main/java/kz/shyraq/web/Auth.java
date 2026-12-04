package kz.shyraq.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import kz.shyraq.model.User;
import kz.shyraq.repo.UserRepository;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/** Кто сейчас вошёл: id пользователя хранится в сессии (cookie JSESSIONID). */
@Component
public class Auth {
    public static final String SESSION_KEY = "uid";
    private final UserRepository users;

    public Auth(UserRepository users) { this.users = users; }

    /** Текущий пользователь или ошибка 401. */
    public User user(HttpSession s) {
        Object id = s.getAttribute(SESSION_KEY);
        if (!(id instanceof Long uid)) throw ApiException.unauthorized();
        User u = users.findById(uid).orElse(null);
        if (u == null || u.isBlocked()) { s.invalidate(); throw ApiException.unauthorized(); }
        if (u.getLastSeenAt() == null || Duration.between(u.getLastSeenAt(), Instant.now()).toMinutes() >= 5) {
            u.setLastSeenAt(Instant.now());
            users.save(u);
        }
        return u;
    }

    /** Текущий пользователь, только если он администратор (иначе 403). */
    public User admin(HttpSession s) {
        User u = user(s);
        if (!u.isAdmin()) throw ApiException.forbidden();
        return u;
    }

    /** Вход: новая id сессии (защита от подмены сессии) и запоминаем пользователя. */
    public void login(HttpServletRequest req, User u) {
        req.getSession(true);
        req.changeSessionId();
        req.getSession().setAttribute(SESSION_KEY, u.getId());
    }
}
