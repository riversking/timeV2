package com.rivers.user.utils;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 拼图滑块验证码：生成 320x160 背景图与对应位置的拼图块，
 * 目标 X 坐标由服务端保存（Redis），前端仅拿到图片与纵向偏移。
 *
 * @author xx
 * @since 2026-11-13
 */
public final class SliderCaptcha {

    public static final int WIDTH = 320;
    public static final int HEIGHT = 160;
    public static final int PIECE_SIZE = 50;
    /** 允许的像素误差（前端按原图坐标提交，不缩放） */
    public static final int TOLERANCE = 6;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Color[] PALETTE = {
            new Color(30, 64, 175), new Color(13, 148, 136), new Color(124, 58, 237),
            new Color(190, 24, 93), new Color(194, 65, 12), new Color(22, 101, 52)
    };

    private SliderCaptcha() {
    }

    public record Captcha(int targetX, int targetY, String backgroundBase64, String pieceBase64) {
    }

    public static Captcha generate() {
        int pieceY = 20 + RANDOM.nextInt(HEIGHT - PIECE_SIZE - 40);
        int targetX = PIECE_SIZE + 24 + RANDOM.nextInt(WIDTH - PIECE_SIZE * 2 - 48);
        BufferedImage background = drawBackground();
        BufferedImage piece = cropPiece(background, targetX, pieceY);
        drawHole(background, targetX, pieceY);
        return new Captcha(targetX, pieceY, toBase64(background), toBase64(piece));
    }

    private static BufferedImage drawBackground() {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            Color from = PALETTE[RANDOM.nextInt(PALETTE.length)];
            Color to = PALETTE[RANDOM.nextInt(PALETTE.length)];
            graphics.setPaint(new GradientPaint(0, 0, from, WIDTH, HEIGHT, to));
            graphics.fillRect(0, 0, WIDTH, HEIGHT);
            for (int i = 0; i < 14; i++) {
                int size = 24 + RANDOM.nextInt(90);
                graphics.setColor(new Color(255, 255, 255, 18 + RANDOM.nextInt(36)));
                graphics.fillOval(RANDOM.nextInt(WIDTH) - size / 2,
                        RANDOM.nextInt(HEIGHT) - size / 2, size, size);
            }
            graphics.setStroke(new BasicStroke(1f));
            for (int i = 0; i < 30; i++) {
                graphics.setColor(new Color(255, 255, 255, 20 + RANDOM.nextInt(30)));
                graphics.drawLine(RANDOM.nextInt(WIDTH), RANDOM.nextInt(HEIGHT),
                        RANDOM.nextInt(WIDTH), RANDOM.nextInt(HEIGHT));
            }
        } finally {
            graphics.dispose();
        }
        return image;
    }

    private static BufferedImage cropPiece(BufferedImage background, int x, int y) {
        BufferedImage piece = new BufferedImage(PIECE_SIZE, PIECE_SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = piece.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setClip(new RoundRectangle2D.Float(0, 0, PIECE_SIZE, PIECE_SIZE, 14, 14));
            graphics.drawImage(background, 0, 0, PIECE_SIZE, PIECE_SIZE,
                    x, y, x + PIECE_SIZE, y + PIECE_SIZE, null);
            graphics.setClip(null);
            graphics.setColor(new Color(255, 255, 255, 220));
            graphics.setStroke(new BasicStroke(2f));
            graphics.draw(new RoundRectangle2D.Float(1, 1, PIECE_SIZE - 2, PIECE_SIZE - 2, 14, 14));
        } finally {
            graphics.dispose();
        }
        return piece;
    }

    private static void drawHole(BufferedImage background, int x, int y) {
        Graphics2D graphics = background.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(new Color(0, 0, 0, 120));
            graphics.fill(new RoundRectangle2D.Float(x, y, PIECE_SIZE, PIECE_SIZE, 14, 14));
            graphics.setColor(new Color(255, 255, 255, 190));
            graphics.setStroke(new BasicStroke(2f));
            graphics.draw(new RoundRectangle2D.Float(x, y, PIECE_SIZE, PIECE_SIZE, 14, 14));
        } finally {
            graphics.dispose();
        }
    }

    private static String toBase64(BufferedImage image) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (IOException e) {
            throw new IllegalStateException("滑块验证码生成失败", e);
        }
    }
}