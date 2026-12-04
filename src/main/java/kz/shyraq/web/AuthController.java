package kz.shyraq.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import kz.shyraq.model.Role;
import kz.shyraq.model.User;
import kz.shyraq.repo.UserRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/** Регистрация и вход по email или номеру телефона. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}$");
    public static final BCryptPasswordEncoder BCRYPT = new BCryptPasswordEncoder();

    private final UserRepository users;
    private final Auth auth;

    public AuthController(UserRepository users, Auth auth) { this.users = users; this.auth = auth; }

    public record RegisterReq(String name, String login, String password) {}
    public record LoginReq(String login, String password) {}
    public record PasswordReq(String oldPassword, String newPassword) {}

    /** Логин — это email или телефон. Телефон приводим к цифрам: 8 701... → 7701... */
    static Login parseLogin(String raw) {
        String s = raw == null ? "" : raw.trim();
        if (s.contains("@")) {
            if (!EMAIL.matcher(s).matches()) throw ApiException.bad("bad_email", "Неверный email");
            return new Login(s.toLowerCase(), null);
        }
        String digits = s.replaceAll("\\D", "");
        if (digits.length() == 11 && digits.startsWith("8")) digits = "7" + digits.substring(1);
        if (digits.length() == 10) digits = "7" + digits;
        if (digits.length() < 11 || digits.length() > 15) throw ApiException.bad("bad_login", "Введите email или номер телефона");
        return new Login(null, digits);
    }

    record Login(String email, String phone) {}

    private Optional<User> find(Login l) {
        return l.email() != null ? users.findByEmailIgnoreCase(l.email()) : users.findByPhone(l.phone());
    }

    @PostMapping("/register")
    public Map<String, Object> register(@RequestBody RegisterReq r, HttpServletRequest req) {
        String name = r.name() == null ? "" : r.name().trim();
        if (name.length() < 2 || name.length() > 80) throw ApiException.bad("bad_name", "Введите имя");
        if (r.password() == null || r.password().length() < 6) throw ApiException.bad("short_password", "Пароль не короче 6 символов");
        Login l = parseLogin(r.login());
        if (find(l).isPresent()) throw ApiException.bad("taken", "Такой пользователь уже есть, попробуйте войти");

        User u = new User();
        u.setDisplayName(name);
        u.setEmail(l.email());
        u.setPhone(l.phone());
        u.setPasswordHash(BCRYPT.encode(r.password()));
        u.setRole(Role.USER);
        users.save(u);
        auth.login(req, u);
        return Views.user(u);
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody LoginReq r, HttpServletRequest req) {
        Login l = parseLogin(r.login());
        User u = find(l).orElse(null);
        if (u == null || r.password() == null || !BCRYPT.matches(r.password(), u.getPasswordHash()))
            throw ApiException.bad("wrong", "Неверный логин или пароль");
        if (u.isBlocked()) throw ApiException.bad("blocked", "Аккаунт заблокирован администратором");
        auth.login(req, u);
        return Views.user(u);
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpSession s) {
        s.invalidate();
        return Map.of("ok", true);
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpSession s) { return Views.user(auth.user(s)); }

    @PostMapping("/password")
    public Map<String, Object> password(@RequestBody PasswordReq r, HttpSession s) {
        User u = auth.user(s);
        if (r.oldPassword() == null || !BCRYPT.matches(r.oldPassword(), u.getPasswordHash()))
            throw ApiException.bad("wrong", "Старый пароль неверный");
        if (r.newPassword() == null || r.newPassword().length() < 6) throw ApiException.bad("short_password", "Пароль не короче 6 символов");
        u.setPasswordHash(BCRYPT.encode(r.newPassword()));
        users.save(u);
        return Map.of("ok", true);
    }
}
