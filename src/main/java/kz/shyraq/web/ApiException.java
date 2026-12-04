package kz.shyraq.web;

import org.springframework.http.HttpStatus;

/** Ошибка, которую сервер отдаёт браузеру как {"error": "код", "message": "текст"}. */
public class ApiException extends RuntimeException {
    public final HttpStatus status;
    public final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static ApiException bad(String code, String msg) { return new ApiException(HttpStatus.BAD_REQUEST, code, msg); }
    public static ApiException unauthorized() { return new ApiException(HttpStatus.UNAUTHORIZED, "login", "Войдите в аккаунт"); }
    public static ApiException forbidden() { return new ApiException(HttpStatus.FORBIDDEN, "forbidden", "Нет доступа"); }
    public static ApiException notFound() { return new ApiException(HttpStatus.NOT_FOUND, "not_found", "Не найдено"); }
}
