package kz.shyraq.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.ProxySelector;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Переводчик слов и фраз.
 * Если задан ключ ИИ (ANTHROPIC_API_KEY) — Claude переводит и объясняет смысл в контексте.
 * Иначе — бесплатный сервис MyMemory: перевод слова и всего предложения.
 */
@Service
public class TranslateService {
    private static final Map<String, String> MM = Map.of("ru", "ru", "kz", "kk", "en", "en");
    private static final Map<String, String> LANG = Map.of("ru", "русский", "kz", "казахский", "en", "английский");
    private static final Map<String, String> LANG_IN = Map.of("ru", "русском", "kz", "казахском", "en", "английском");

    private final HttpClient http = HttpClient.newBuilder()
            .proxy(ProxySelector.getDefault())
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private final ObjectMapper json = new ObjectMapper();
    /** Небольшой кэш, чтобы одно и то же слово не переводить дважды. */
    private final Map<String, Map<String, Object>> cache = new LinkedHashMap<>(256, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Map<String, Object>> e) { return size() > 500; }
    };

    @Value("${shyraq.ai.key:}") private String aiKey;
    @Value("${shyraq.ai.model:claude-haiku-5-5}") private String aiModel;

    public boolean aiEnabled() { return aiKey != null && !aiKey.isBlank(); }

    public Map<String, Object> translate(String word, String context, String from, String to, String bookTitle) throws Exception {
        if (!MM.containsKey(from)) from = "ru";
        if (!MM.containsKey(to)) to = "ru";
        String key = word + "|" + context + "|" + from + "|" + to + "|" + aiEnabled();
        synchronized (cache) { if (cache.containsKey(key)) return cache.get(key); }
        Map<String, Object> result = aiEnabled() ? viaAi(word, context, from, to, bookTitle) : viaMyMemory(word, context, from, to);
        synchronized (cache) { cache.put(key, result); }
        return result;
    }

    /* ---------- Claude ---------- */

    private Map<String, Object> viaAi(String word, String ctx, String from, String to, String book) throws Exception {
        String prompt = """
                Ты словарь-помощник в онлайн-читальне. Читатель нажал на слово или выделил фразу в книге.
                Книга: «%s». Язык текста: %s.
                Фрагмент: «%s»
                Контекст: «%s»

                Ответь на %s языке, просто, как для школьника. Объясняй смысл именно в этом контексте.
                Верни только JSON без пояснений:
                {"lemma":"начальная форма слова (для фразы — как в тексте)","pos":"часть речи коротко, для фразы пусто","translation":"короткий перевод, 1-4 слова","meaning":"что это значит здесь, 1-2 предложения","note":"если слово редкое, устаревшее или диалектное — скажи и дай современный вариант; иначе пусто"}
                """.formatted(book, LANG.get(from), word, ctx, LANG_IN.get(to));

        ObjectNode body = json.createObjectNode();
        body.put("model", aiModel);
        body.put("max_tokens", 400);
        body.putArray("messages").addObject().put("role", "user").put("content", prompt);

        HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.anthropic.com/v1/messages"))
                .timeout(Duration.ofSeconds(30))
                .header("content-type", "application/json")
                .header("x-api-key", aiKey)
                .header("anthropic-version", "2023-06-01")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                .build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() == 429) throw new TranslateException("rate");
        if (res.statusCode() != 200) throw new TranslateException("fail");

        StringBuilder text = new StringBuilder();
        for (JsonNode c : json.readTree(res.body()).path("content")) text.append(c.path("text").asText(""));
        Matcher m = Pattern.compile("\\{[\\s\\S]*}").matcher(text);
        Map<String, Object> out = new LinkedHashMap<>();
        try {
            JsonNode r = json.readTree(m.find() ? m.group() : text.toString());
            for (String f : new String[]{"lemma", "pos", "translation", "meaning", "note"}) out.put(f, r.path(f).asText(""));
        } catch (Exception e) {
            out.put("translation", "");
            out.put("meaning", text.toString());
        }
        out.put("ai", true);
        return out;
    }

    /* ---------- MyMemory (бесплатно, без ключа) ---------- */

    private Map<String, Object> viaMyMemory(String word, String ctx, String from, String to) throws Exception {
        if (from.equals(to)) to = from.equals("ru") ? "kz" : "ru";
        final String target = to, source = from;
        boolean phrase = word.trim().contains(" ");
        CompletableFuture<String> wordF = CompletableFuture.supplyAsync(() -> tr(word, source, target));
        CompletableFuture<String> ctxF = phrase ? CompletableFuture.completedFuture("")
                : CompletableFuture.supplyAsync(() -> { try { return tr(ctx.replaceAll("^…|…$", ""), source, target); } catch (Exception e) { return ""; } });
        Map<String, Object> out = new LinkedHashMap<>();
        try {
            out.put("translation", wordF.get());
        } catch (java.util.concurrent.ExecutionException e) {
            if (e.getCause() instanceof TranslateException te) throw te;
            throw new TranslateException("fail");
        }
        out.put("meaning", ctxF.get());
        out.put("lemma", ""); out.put("pos", ""); out.put("note", "");
        out.put("ai", false);
        return out;
    }

    /** Сначала Google (бесплатный адрес без ключа), если не вышло — MyMemory. */
    private String tr(String text, String from, String to) {
        try { return gtx(text, from, to); }
        catch (Exception e) { return mm(text, from, to); }
    }

    private String gtx(String text, String from, String to) throws Exception {
        String q = text.length() > 1000 ? text.substring(0, 1000) : text;
        String url = "https://translate.googleapis.com/translate_a/single?client=gtx&dt=t&sl=" + MM.get(from)
                + "&tl=" + MM.get(to) + "&q=" + URLEncoder.encode(q, StandardCharsets.UTF_8);
        HttpResponse<String> res = http.send(HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", "Mozilla/5.0")
                .timeout(Duration.ofSeconds(10)).GET().build(), HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) throw new TranslateException("fail");
        StringBuilder sb = new StringBuilder();
        for (JsonNode part : json.readTree(res.body()).path(0)) sb.append(part.path(0).asText(""));
        String tx = sb.toString().trim();
        if (tx.isEmpty()) throw new TranslateException("fail");
        return tx;
    }

    private String mm(String text, String from, String to) {
        try {
            String q = text.length() > 450 ? text.substring(0, 450) : text;
            String url = "https://api.mymemory.translated.net/get?q=" + URLEncoder.encode(q, StandardCharsets.UTF_8)
                    + "&langpair=" + MM.get(from) + "|" + MM.get(to);
            HttpResponse<String> res = http.send(HttpRequest.newBuilder(URI.create(url.replace("|", "%7C")))
                    .timeout(Duration.ofSeconds(15)).GET().build(), HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 429) throw new TranslateException("rate");
            JsonNode j = json.readTree(res.body());
            String tx = j.path("responseData").path("translatedText").asText("");
            if (j.path("responseStatus").asInt(200) == 429 || j.path("quotaFinished").asBoolean(false) || tx.contains("MYMEMORY WARNING"))
                throw new TranslateException("rate");
            if (tx.isBlank()) throw new TranslateException("fail");
            return tx;
        } catch (TranslateException e) {
            throw e;
        } catch (Exception e) {
            throw new TranslateException("fail");
        }
    }

    /** Ошибка перевода: code = "rate" (сервис перегружен) или "fail". */
    public static class TranslateException extends RuntimeException {
        public final String code;
        public TranslateException(String code) { super(code); this.code = code; }
    }
}
