package kz.shyraq.service;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

/** Готовит картинку обложки: проверяет, что это изображение, и уменьшает до 600 px по ширине. */
public final class CoverImage {
    public static final int MAX_BYTES = 5 * 1024 * 1024;
    private CoverImage() {}

    public record Img(String mime, byte[] data) {}

    /** null — если это не картинка. */
    public static Img prepare(byte[] raw, String mimeHint) {
        if (raw == null || raw.length == 0 || raw.length > MAX_BYTES) return null;
        try {
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(raw));
            if (src == null) {
                // WebP и подобные Java не читает — сохраняем как есть, браузер сам покажет
                String m = sniff(raw);
                return m == null ? null : new Img(m, raw);
            }
            int w = src.getWidth(), h = src.getHeight();
            if (w < 40 || h < 40) return null;
            if (w <= 600 && raw.length < 400_000) return new Img(sniff(raw) != null ? sniff(raw) : "image/jpeg", raw);
            int nw = Math.min(600, w), nh = (int) Math.round(h * (nw / (double) w));
            BufferedImage out = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = out.createGraphics();
            g.setColor(Color.WHITE); g.fillRect(0, 0, nw, nh);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, nw, nh, null);
            g.dispose();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            ImageIO.write(out, "jpg", bo);
            return new Img("image/jpeg", bo.toByteArray());
        } catch (Exception e) {
            return null;
        }
    }

    static String sniff(byte[] b) {
        if (b.length > 3 && (b[0] & 0xff) == 0xFF && (b[1] & 0xff) == 0xD8) return "image/jpeg";
        if (b.length > 8 && (b[0] & 0xff) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return "image/png";
        if (b.length > 6 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F') return "image/gif";
        if (b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return "image/webp";
        return null;
    }
}
