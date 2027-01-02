package com.rivers.user.utils;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 图片验证码：4 位字符（去除易混淆的 0/O/1/I）+ 干扰线/噪点，PNG 转 Base64 下发
 *
 * @author xx
 * @since 2026-11-07
 */
public final class ImageCaptcha {

    private static final char[] CHARS = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ".toCharArray();
    private static final int CODE_LENGTH = 4;
    private static final int WIDTH = 120;
    private static final int HEIGHT = 40;
    private static final SecureRandom RANDOM = new SecureRandom();

    private ImageCaptcha() {
    }

    public record Captcha(String code, String imageBase64) {
    }

    public static Captcha generate() {
        StringBuilder code = new StringBuilder(CODE_LENGTH);
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(new Color(245, 247, 250));
            graphics.fillRect(0, 0, WIDTH, HEIGHT);
            graphics.setStroke(new BasicStroke(1.2f));
            for (int i = 0; i < 6; i++) {
                graphics.setColor(randomColor(150, 220));
                graphics.drawLine(RANDOM.nextInt(WIDTH), RANDOM.nextInt(HEIGHT),
                        RANDOM.nextInt(WIDTH), RANDOM.nextInt(HEIGHT));
            }
            graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 26));
            for (int i = 0; i < CODE_LENGTH; i++) {
                char c = CHARS[RANDOM.nextInt(CHARS.length)];
                code.append(c);
                graphics.setColor(randomColor(20, 140));
                int x = 12 + i * 26;
                int y = 30;
                AffineTransform origin = graphics.getTransform();
                graphics.rotate((RANDOM.nextDouble() - 0.5) * 0.5, x, y);
                graphics.drawString(String.valueOf(c), x, y);
                graphics.setTransform(origin);
            }
            for (int i = 0; i < 30; i++) {
                graphics.setColor(randomColor(150, 220));
                graphics.fillRect(RANDOM.nextInt(WIDTH), RANDOM.nextInt(HEIGHT), 2, 2);
            }
        } finally {
            graphics.dispose();
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return new Captcha(code.toString(), Base64.getEncoder().encodeToString(out.toByteArray()));
        } catch (IOException e) {
            throw new IllegalStateException("验证码生成失败", e);
        }
    }

    private static Color randomColor(int min, int max) {
        int bound = max - min;
        return new Color(min + RANDOM.nextInt(bound), min + RANDOM.nextInt(bound), min + RANDOM.nextInt(bound));
    }
}
