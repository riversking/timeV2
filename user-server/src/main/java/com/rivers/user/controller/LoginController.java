package com.rivers.user.controller;

import com.rivers.core.vo.ResultVO;
import com.rivers.proto.*;
import com.rivers.user.service.ILoginService;
import org.apache.commons.lang3.StringUtils;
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

    private final ILoginService loginService;

    public LoginController(ILoginService loginService) {
        this.loginService = loginService;
    }

    @PostMapping("login")
    public Mono<ResultVO<AutoLoginRes>> login(@RequestBody LoginReq loginReq) {
        return loginService.login(loginReq);
    }

    @PostMapping("autoLogin")
    public Mono<ResultVO<AutoLoginRes>> autoLogin(@RequestHeader("Authorization") String authHeader) {
        return loginService.autoLogin(authHeader);
    }

    /**
     * C 端门户登录：独立用户表与 portal 会话域，与后台管理登录隔离
     */
    @PostMapping("/portal/login")
    public Mono<ResultVO<AutoLoginRes>> portalLogin(@RequestBody LoginReq loginReq) {
        return loginService.portalLogin(loginReq);
    }

    /**
     * C 端开放注册：图片验证码 + 网关注入 X-Client-IP 限流，成功自动登录
     */
    @PostMapping("/portal/register")
    public Mono<ResultVO<AutoLoginRes>> portalRegister(@RequestBody PortalRegisterReq registerReq,
                                                       @RequestHeader(value = "X-Client-IP", required = false)
                                                       String clientIp,
                                                       ServerWebExchange exchange) {
        return loginService.portalRegister(registerReq, resolveClientIp(clientIp, exchange));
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

    private String resolveClientIp(String clientIp, ServerWebExchange exchange) {
        return StringUtils.defaultIfBlank(clientIp,
                Optional.ofNullable(exchange.getRequest().getRemoteAddress())
                        .map(address -> address.getAddress().getHostAddress())
                        .orElse(""));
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
    public Mono<ResultVO<Void>> confirmQrCode(@RequestBody ConfirmQrCodeReq confirmQrCodeReq) {
        return loginService.confirmQrCode(confirmQrCodeReq);
    }
}
