package com.rivers.user.controller;

import com.rivers.core.constant.SessionConstant;
import com.rivers.core.vo.ResultVO;
import com.rivers.proto.*;
import com.rivers.user.service.ILoginService;
import com.rivers.user.vo.SliderCaptchaVO;
import com.rivers.user.vo.SliderVerifyReq;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Optional;

/**
 * @author xx
 */
@RestController
public class LoginController {

    private static final String SESSION_COOKIE = "NBA_SESSION";

    private final ILoginService loginService;

    public LoginController(ILoginService loginService) {
        this.loginService = loginService;
    }

    @PostMapping("login")
    public Mono<ResultVO<AutoLoginRes>> login(
            @RequestBody LoginReq loginReq,
            @RequestHeader(value = "X-Client-IP", required = false) String clientIp,
            ServerWebExchange exchange) {
        return withAdminSessionCookie(
                loginService.login(loginReq, resolveClientIp(clientIp, exchange)), exchange);
    }

    @PostMapping("autoLogin")
    public Mono<ResultVO<AutoLoginRes>> autoLogin(@RequestHeader("Authorization") String authHeader,
                                                  ServerWebExchange exchange) {
        return withAdminSessionCookie(loginService.autoLogin(authHeader), exchange);
    }

    /**
     * C 端门户登录：独立用户表与 portal 会话域，与后台管理登录隔离
     */
    @PostMapping("/portal/login")
    public Mono<ResultVO<AutoLoginRes>> portalLogin(
            @RequestBody LoginReq loginReq,
            @RequestHeader(value = "X-Client-IP", required = false) String clientIp,
            @RequestHeader(value = "X-Captcha-Ticket", required = false) String captchaTicket,
            ServerWebExchange exchange) {
        return withSessionCookie(
                loginService.portalLogin(loginReq, resolveClientIp(clientIp, exchange), captchaTicket),
                exchange);
    }

    /**
     * C 端开放注册：图片验证码 + 网关注入 X-Client-IP 限流，成功自动登录
     */
    @PostMapping("/portal/register")
    public Mono<ResultVO<AutoLoginRes>> portalRegister(@RequestBody PortalRegisterReq registerReq,
                                                       @RequestHeader(value = "X-Client-IP", required = false)
                                                       String clientIp,
                                                       ServerWebExchange exchange) {
        return withSessionCookie(
                loginService.portalRegister(registerReq, resolveClientIp(clientIp, exchange)), exchange);
    }

    /**
     * 注册图片验证码（公开接口，IP 限流）
     */
    @GetMapping("/portal/captcha")
    public Mono<ResultVO<PortalCaptchaRes>> portalCaptcha(
            @RequestHeader(value = "X-Client-IP", required = false) String clientIp,
            ServerWebExchange exchange) {
        return loginService.generateCaptcha(resolveClientIp(clientIp, exchange));
    }

    /**
     * 登录滑块验证码（公开接口，IP 限流）
     */
    @GetMapping("/portal/slider/captcha")
    public Mono<ResultVO<SliderCaptchaVO>> sliderCaptcha(
            @RequestHeader(value = "X-Client-IP", required = false) String clientIp,
            ServerWebExchange exchange) {
        return loginService.generateSliderCaptcha(resolveClientIp(clientIp, exchange));
    }

    /**
     * 滑块位置校验，成功返回一次性登录票据（登录时通过 X-Captcha-Ticket 提交）
     */
    @PostMapping("/portal/slider/verify")
    public Mono<ResultVO<String>> verifySlider(
            @RequestBody SliderVerifyReq req,
            @RequestHeader(value = "X-Client-IP", required = false) String clientIp,
            ServerWebExchange exchange) {
        return loginService.verifySliderCaptcha(req, resolveClientIp(clientIp, exchange));
    }

    private String resolveClientIp(String clientIp, ServerWebExchange exchange) {
        return StringUtils.defaultIfBlank(clientIp,
                Optional.ofNullable(exchange.getRequest().getRemoteAddress())
                        .map(address -> address.getAddress().getHostAddress())
                        .orElse(""));
    }

    /**
     * 登录成功后写 HttpOnly Cookie；后台响应保留 token 以兼容脚本/API 客户端，
     * 浏览器端不再读取或持久化 token。
     */
    private Mono<ResultVO<AutoLoginRes>> withAdminSessionCookie(Mono<ResultVO<AutoLoginRes>> result,
                                                                ServerWebExchange exchange) {
        return result.doOnNext(vo -> addSessionCookie(vo, exchange));
    }

    /**
     * C 端登录成功后写 HttpOnly Cookie，并从响应中移除 sessionId。
     */
    private Mono<ResultVO<AutoLoginRes>> withSessionCookie(Mono<ResultVO<AutoLoginRes>> result,
                                                           ServerWebExchange exchange) {
        return result.map(vo -> {
            if (!addSessionCookie(vo, exchange)) {
                return vo;
            }
            return ResultVO.ok(AutoLoginRes.getDefaultInstance());
        });
    }

    private boolean addSessionCookie(ResultVO<AutoLoginRes> vo, ServerWebExchange exchange) {
        if (vo == null || !Integer.valueOf(200).equals(vo.getCode())
                || vo.getData() == null || StringUtils.isBlank(vo.getData().getToken())) {
            return false;
        }
        String forwardedProto = exchange.getRequest().getHeaders().getFirst("X-Forwarded-Proto");
        boolean secure = "https".equalsIgnoreCase(forwardedProto)
                || "https".equalsIgnoreCase(exchange.getRequest().getURI().getScheme());
        exchange.getResponse().addCookie(ResponseCookie.from(SESSION_COOKIE, vo.getData().getToken())
                .httpOnly(true)
                .secure(secure)
                .sameSite("Lax")
                .path("/")
                .maxAge(SessionConstant.SESSION_TTL)
                .build());
        return true;
    }

    @PostMapping("/qrcode/generate")
    public Mono<ResultVO<QrCodeRes>> generateQrCode() {
        return loginService.generateQrCode();
    }

    // ✅ HTTP POST - 扫描二维码（移动端调用）
    @PostMapping("/qrcode/scan")
    public Mono<ResultVO<Void>> scanQrCode(@RequestBody ScanQrCodeReq scanQrCodeReq) {
        return loginService.scanQrCode(scanQrCodeReq);
    }

    // ✅ HTTP POST - 确认登录（移动端调用）
    @PostMapping("/qrcode/confirm")
    public Mono<ResultVO<Void>> confirmQrCode(
            @RequestBody ConfirmQrCodeReq confirmQrCodeReq,
            @RequestHeader(value = "X-User-Id", required = false) String userId) {
        return loginService.confirmQrCode(confirmQrCodeReq, userId);
    }

    /**
     * 刷新页领取扫码确认后的会话（一次性 QR session）
     */
    @PostMapping("/qrcode/claim")
    public Mono<ResultVO<AutoLoginRes>> claimQrSession(@RequestBody ClaimQrSessionReq req,
                                                       ServerWebExchange exchange) {
        return withAdminSessionCookie(loginService.claimQrSession(req), exchange);
    }
}
