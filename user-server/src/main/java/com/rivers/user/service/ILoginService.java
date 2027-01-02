package com.rivers.user.service;

import com.rivers.core.vo.ResultVO;
import com.rivers.proto.*;
import com.rivers.user.vo.SliderCaptchaVO;
import com.rivers.user.vo.SliderVerifyReq;
import reactor.core.publisher.Mono;

/**
 * @author xx
 */
public interface ILoginService {

    Mono<ResultVO<AutoLoginRes>> login(LoginReq loginReq, String clientIp);

    Mono<ResultVO<AutoLoginRes>> autoLogin(String authHeader);

    /**
     * C 端门户登录（独立用户表，签发 portal 会话）；captchaTicket 为滑块校验通过后签发的一次性票据
     */
    Mono<ResultVO<AutoLoginRes>> portalLogin(LoginReq loginReq, String clientIp, String captchaTicket);

    /**
     * C 端注册（图片验证码 + 用户名/密码校验 + IP/用户名限流，成功自动登录）
     */
    Mono<ResultVO<AutoLoginRes>> portalRegister(PortalRegisterReq loginReq, String clientIp);

    /**
     * 生成注册图片验证码（验证码存 Redis，2 分钟有效、一次性消费）
     */
    Mono<ResultVO<PortalCaptchaRes>> generateCaptcha(String clientIp);

    /**
     * 生成登录滑块验证码（拼图块 + 背景图，答案存 Redis 2 分钟）
     */
    Mono<ResultVO<SliderCaptchaVO>> generateSliderCaptcha(String clientIp);

    /**
     * 校验滑块位置，成功后签发一次性登录票据（绑定 IP，2 分钟有效）
     */
    Mono<ResultVO<String>> verifySliderCaptcha(SliderVerifyReq req, String clientIp);

    Mono<ResultVO<QrCodeRes>> generateQrCode();

    Mono<ResultVO<Void>> scanQrCode(ScanQrCodeReq scanQrCodeReq);

    Mono<ResultVO<Void>> confirmQrCode(ConfirmQrCodeReq confirmQrCodeReq, String requesterId);

    /**
     * 刷新页领取扫码确认后的会话（一次性读取并消费）
     */
    Mono<ResultVO<AutoLoginRes>> claimQrSession(ClaimQrSessionReq req);

}
