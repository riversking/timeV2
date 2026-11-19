package com.rivers.user.vo;

/**
 * 滑块验证码下发数据：答案（目标 X）不下发，由服务端 Redis 保存。
 *
 * @author xx
 * @since 2026-11-13
 */
public record SliderCaptchaVO(String captchaId,
                              String background,
                              String piece,
                              int pieceY,
                              int width,
                              int height,
                              int pieceSize) {
}