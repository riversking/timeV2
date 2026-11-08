package com.rivers.user.service;

import com.rivers.core.vo.ResultVO;
import com.rivers.proto.*;
import reactor.core.publisher.Mono;

/**
 * @author xx
 */
public interface ILoginService {

    Mono<ResultVO<AutoLoginRes>> login(LoginReq loginReq);

    Mono<ResultVO<AutoLoginRes>> autoLogin(String authHeader);

    /**
     * C 端门户登录（独立用户表，签发 portal 会话）
     */
    Mono<ResultVO<AutoLoginRes>> portalLogin(LoginReq loginReq);

    /**
     * C 端注册（图片验证码 + 用户名/密码校验 + IP/用户名限流，成功自动登录）
     */
    Mono<ResultVO<AutoLoginRes>> portalRegister(PortalRegisterReq loginReq, String clientIp);

    /**
     * 生成注册图片验证码（验证码存 Redis，2 分钟有效、一次性消费）
     */
    Mono<ResultVO<PortalCaptchaRes>> generateCaptcha(String clientIp);

    Mono<ResultVO<QrCodeRes>> generateQrCode();

    Mono<ResultVO<Void>> scanQrCode(ScanQrCodeReq scanQrCodeReq);

    Mono<ResultVO<Void>> confirmQrCode(ConfirmQrCodeReq confirmQrCodeReq);

}
