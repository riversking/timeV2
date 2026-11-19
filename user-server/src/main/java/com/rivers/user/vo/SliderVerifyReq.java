package com.rivers.user.vo;

/**
 * 滑块校验入参：x 为拼图块在背景图原图中的左边界像素坐标。
 *
 * @author xx
 * @since 2026-11-13
 */
public record SliderVerifyReq(String captchaId, int x) {
}