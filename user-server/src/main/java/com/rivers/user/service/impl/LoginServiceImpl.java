package com.rivers.user.service.impl;

import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.json.JSONUtil;
import com.rivers.core.constant.SessionConstant;
import com.rivers.core.entity.LoginUser;
import com.rivers.core.entity.SessionInfo;
import com.rivers.core.vo.ResultVO;
import com.rivers.proto.*;
import com.rivers.user.config.QrCodeWebSocketHandler;
import com.rivers.user.entity.PortalUserEntity;
import com.rivers.user.entity.TimerUser;
import com.rivers.user.repository.PortalUserRepository;
import com.rivers.user.repository.TimerUserRepository;
import com.rivers.user.service.ILoginService;
import com.rivers.user.util.ImageCaptcha;
import com.rivers.user.util.PasswordHasher;
import com.rivers.user.util.PortalAccountValidator;
import com.rivers.user.util.SliderCaptcha;
import com.rivers.user.vo.SliderCaptchaVO;
import com.rivers.user.vo.SliderVerifyReq;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

/**
 * SSO 登录服务 — 纯 Session Bearer 模式（无 JWT / 无 token 键）
 * <p>
 * session:{sid} 固定 30 天绝对期限不续期；12h 轮换、宽限与盗用吊销由网关负责。
 * 返回值仅含 userId / username，不含任何 token。
 */
@Service
@Slf4j
public class LoginServiceImpl implements ILoginService {

    private static final String FAIL_PREFIX = "login:fail:";
    private static final String LOGIN_IP_FAIL_PREFIX = "login:fail:ip:";
    private static final String PORTAL_FAIL_PREFIX = "portal:login:fail:";
    private static final String PORTAL_LOGIN_IP_FAIL_PREFIX = "portal:login:fail:ip:";
    private static final String REGISTER_IP_PREFIX = "portal:register:ip:";
    private static final String REGISTER_NAME_PREFIX = "portal:register:name:";
    private static final String CAPTCHA_PREFIX = "portal:captcha:";
    private static final String CAPTCHA_IP_PREFIX = "portal:captcha:ip:";
    private static final String SLIDER_PREFIX = "portal:slider:";
    private static final String SLIDER_TICKET_PREFIX = "portal:slider:ticket:";
    private static final Duration SLIDER_TTL = Duration.ofMinutes(2);
    private static final long SLIDER_MIN_DURATION_MS = 250L;
    private static final long REGISTER_IP_LIMIT = 5L;
    private static final long REGISTER_NAME_LIMIT = 3L;
    private static final long CAPTCHA_IP_LIMIT = 30L;
    private static final Duration REGISTER_WINDOW = Duration.ofHours(1);
    private static final Duration CAPTCHA_TTL = Duration.ofMinutes(2);
    private static final String QR_STATUS_PREFIX = "qr:status:";
    private static final String QR_USER_PREFIX = "qr:user:";
    private static final String QR_SESSION_PREFIX = "qr:session:";
    private static final String BASIC_AUTH_PREFIX = "Basic ";
    private static final long QR_CODE_EXPIRE_SECONDS = 300L;
    private static final long FAIL_LIMIT = 5L;
    private static final long IP_FAIL_LIMIT = 30L;
    private static final long FAIL_WINDOW_HOURS = 1L;
    private static final String NO_USER = "用户不存在";
    private static final String BAD_CREDENTIALS = "用户名或密码错误";
    private static final String TOO_MANY_REQUESTS = "请求过于频繁，请稍后再试";
    private static final String ACCOUNT_DISABLED = "账号已被禁用";
    private static final String SCANNED = "SCANNED";
    private static final String WAIT_SCAN = "WAIT_SCAN";
    private static final Duration QR_TTL = Duration.ofSeconds(QR_CODE_EXPIRE_SECONDS);
    private static final String USER_ID = "userId";
    private static final String USERNAME = "username";
    private static final Integer NOT_DELETED = 0;

    private final TimerUserRepository timerUserRepository;
    private final PortalUserRepository portalUserRepository;
    private final QrCodeWebSocketHandler qrCodeWebSocketHandler;
    private final ReactiveStringRedisTemplate reactiveRedisTemplate;
    private final ObjectMapper objectMapper;

    public LoginServiceImpl(TimerUserRepository timerUserRepository,
                            PortalUserRepository portalUserRepository,
                            QrCodeWebSocketHandler qrCodeWebSocketHandler,
                            ReactiveStringRedisTemplate reactiveRedisTemplate,
                            ObjectMapper objectMapper) {
        this.timerUserRepository = timerUserRepository;
        this.portalUserRepository = portalUserRepository;
        this.qrCodeWebSocketHandler = qrCodeWebSocketHandler;
        this.reactiveRedisTemplate = reactiveRedisTemplate;
        this.objectMapper = objectMapper;
    }

    // ═══════════════════════════════════════════════════════════════
    //  密码 / 自动登录
    // ═══════════════════════════════════════════════════════════════

    @Override
    public Mono<ResultVO<AutoLoginRes>> login(LoginReq req, String clientIp) {
        String username = req.getUsername();
        String password = req.getPassword();
        if (StringUtils.isBlank(username) || StringUtils.isBlank(password)) {
            return Mono.just(ResultVO.fail(BAD_CREDENTIALS));
        }
        String basicToken = Base64.getEncoder()
                .encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
        return doLogin(BASIC_AUTH_PREFIX + basicToken, clientIp);
    }

    @Override
    public Mono<ResultVO<AutoLoginRes>> autoLogin(String authHeader) {
        return doLogin(authHeader, null);
    }

    /**
     * C 端门户登录：独立用户表校验，签发 realm=portal 的会话，
     * 与后台管理账号/会话完全隔离（网关按会话域限制管理接口访问）
     */
    @Override
    public Mono<ResultVO<AutoLoginRes>> portalLogin(LoginReq req, String clientIp, String captchaTicket) {
        return consumeSliderTicket(captchaTicket, clientIp)
                .flatMap(passed -> Boolean.TRUE.equals(passed)
                        ? doPortalLogin(req, clientIp)
                        : Mono.just(ResultVO.<AutoLoginRes>fail("请先完成滑块验证")));
    }

    private Mono<ResultVO<AutoLoginRes>> doPortalLogin(LoginReq req, String clientIp) {
        String username = req.getUsername();
        String password = req.getPassword();
        if (StringUtils.isBlank(username) || StringUtils.isBlank(password)) {
            return Mono.just(ResultVO.fail(BAD_CREDENTIALS));
        }
        String accountFailKey = PORTAL_FAIL_PREFIX + username;
        String ipFailKey = PORTAL_LOGIN_IP_FAIL_PREFIX + normalizeIp(clientIp);
        return isLoginBlocked(accountFailKey, ipFailKey)
                .flatMap(blocked -> {
                    if (Boolean.TRUE.equals(blocked)) {
                        return Mono.just(ResultVO.<AutoLoginRes>fail(TOO_MANY_REQUESTS));
                    }
                    return portalUserRepository.findByUsernameAndIsDeleted(username, NOT_DELETED)
                            .flatMap(user -> {
                                if ("1".equals(user.getIsDisable())) {
                                    return Mono.just(ResultVO.<AutoLoginRes>fail(ACCOUNT_DISABLED));
                                }
                                return verifyPasswordAsync(password, user)
                                        .flatMap(valid -> Boolean.TRUE.equals(valid)
                                                ? loginPortalSuccess(user, password, accountFailKey)
                                                : handleFailCount(accountFailKey, ipFailKey));
                            })
                            .switchIfEmpty(Mono.defer(() -> verifyDummy(password)
                                    .then(handleFailCount(accountFailKey, ipFailKey))));
                });
    }

    /**
     * 门户登录成功：把历史 SHA-256 哈希透明升级为 PBKDF2，并清理账号失败计数
     */
    private Mono<ResultVO<AutoLoginRes>> loginPortalSuccess(PortalUserEntity user, String rawPassword,
                                                            String accountFailKey) {
        return upgradePasswordIfLegacy(user, rawPassword)
                .flatMap(loginUser -> reactiveRedisTemplate.delete(accountFailKey)
                        .then(buildPortalSession(buildPortalLoginUser(loginUser)))
                        .map(sessionId -> {
                            log.info("门户登录成功: portalUserId={}", user.getPortalUserId());
                            return ResultVO.ok(AutoLoginRes.newBuilder()
                                    .setToken(sessionId)
                                    .build());
                        }));
    }

    private Mono<PortalUserEntity> upgradePasswordIfLegacy(PortalUserEntity user, String rawPassword) {
        if (!PasswordHasher.needsRehash(user.getPassword())) {
            return Mono.just(user);
        }
        return Mono.fromCallable(() -> {
                    String salt = PasswordHasher.generateSalt();
                    return new String[]{salt, PasswordHasher.hash(rawPassword, salt)};
                })
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(values -> portalUserRepository
                        .updatePassword(user.getPortalUserId(), values[0], values[1])
                        .doOnNext(rows -> {
                            if (rows > 0) {
                                log.info("门户密码哈希已升级为 PBKDF2: portalUserId={}",
                                        user.getPortalUserId());
                            }
                        })
                        .thenReturn(user)
                        .onErrorResume(e -> {
                            log.warn("门户密码哈希升级失败，继续登录: portalUserId={}, err={}",
                                    user.getPortalUserId(), e.getMessage());
                            return Mono.just(user);
                        }));
    }

    private static Mono<Boolean> verifyPasswordAsync(String rawPassword, PortalUserEntity user) {
        return Mono.fromCallable(() ->
                        PasswordHasher.verify(rawPassword, user.getSalt(), user.getPassword()))
                .subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * C 端注册：独立用户表，用户名/密码规则校验 + IP/用户名双维度基础限流，
     * 注册成功直接签发 portal 会话（自动登录）
     */
    @Override
    public Mono<ResultVO<AutoLoginRes>> portalRegister(PortalRegisterReq req, String clientIp) {
        String username = StringUtils.trimToEmpty(req.getUsername());
        String password = req.getPassword();
        String ip = StringUtils.defaultIfBlank(clientIp, "unknown");
        return checkLimit(REGISTER_IP_PREFIX + ip, REGISTER_IP_LIMIT, REGISTER_WINDOW)
                .flatMap(ipAllowed -> Boolean.TRUE.equals(ipAllowed)
                        ? checkLimit(REGISTER_NAME_PREFIX + username, REGISTER_NAME_LIMIT, REGISTER_WINDOW)
                        : Mono.just(false))
                .flatMap(allowed -> {
                    if (!Boolean.TRUE.equals(allowed)) {
                        return Mono.just(ResultVO.<AutoLoginRes>fail("注册过于频繁，请稍后再试"));
                    }
                    return verifyCaptcha(req.getCaptchaId(), req.getCaptchaCode())
                            .flatMap(captchaOk -> {
                                if (!Boolean.TRUE.equals(captchaOk)) {
                                    return Mono.just(ResultVO.<AutoLoginRes>fail("验证码错误或已过期"));
                                }
                                return registerPortalUser(username, password);
                            });
                })
                .onErrorResume(Exception.class, e -> {
                    log.error("门户注册失败: username={}", username, e);
                    return Mono.just(ResultVO.fail("注册失败，请稍后重试"));
                });
    }

    private Mono<ResultVO<AutoLoginRes>> registerPortalUser(String username, String password) {
        String invalid = PortalAccountValidator.validate(username, password);
        if (invalid != null) {
            return Mono.just(ResultVO.<AutoLoginRes>fail(invalid));
        }
        return portalUserRepository.existsByUsernameAndIsDeleted(username, NOT_DELETED)
                .flatMap(exists -> Boolean.TRUE.equals(exists)
                        ? Mono.just(ResultVO.<AutoLoginRes>fail("用户名已存在"))
                        : createPortalUser(username, password));
    }

    /**
     * 图片验证码：每 IP 每小时限 30 次，码存 Redis 2 分钟
     */
    @Override
    public Mono<ResultVO<PortalCaptchaRes>> generateCaptcha(String clientIp) {
        String ip = StringUtils.defaultIfBlank(clientIp, "unknown");
        return checkLimit(CAPTCHA_IP_PREFIX + ip, CAPTCHA_IP_LIMIT, REGISTER_WINDOW)
                .flatMap(allowed -> {
                    if (!Boolean.TRUE.equals(allowed)) {
                        return Mono.just(ResultVO.<PortalCaptchaRes>fail("请求过于频繁，请稍后再试"));
                    }
                    return Mono.fromCallable(ImageCaptcha::generate)
                            .subscribeOn(Schedulers.boundedElastic())
                            .flatMap(captcha -> {
                                String captchaId = UUID.randomUUID().toString();
                                return reactiveRedisTemplate.opsForValue()
                                        .set(CAPTCHA_PREFIX + captchaId,
                                                captcha.code().toLowerCase(), CAPTCHA_TTL)
                                        .map(ok -> ResultVO.ok(PortalCaptchaRes.newBuilder()
                                                .setCaptchaId(captchaId)
                                                .setImageBase64(captcha.imageBase64())
                                                .build()));
                            });
                })
                .onErrorResume(Exception.class, e -> {
                    log.error("生成图片验证码失败", e);
                    return Mono.just(ResultVO.fail("验证码生成失败"));
                });
    }

    /**
     * 验证码一次性消费：GETDEL 后比对（忽略大小写），过期/已用/不匹配均返回 false
     */
    private Mono<Boolean> verifyCaptcha(String captchaId, String captchaCode) {
        if (StringUtils.isBlank(captchaId) || StringUtils.isBlank(captchaCode)) {
            return Mono.just(false);
        }
        return reactiveRedisTemplate.opsForValue().getAndDelete(CAPTCHA_PREFIX + captchaId)
                .map(stored -> stored.equalsIgnoreCase(captchaCode.trim()))
                .defaultIfEmpty(false);
    }

    /**
     * 登录滑块验证码：每 IP 每小时限 30 次，目标 X 存 Redis 2 分钟
     */
    @Override
    public Mono<ResultVO<SliderCaptchaVO>> generateSliderCaptcha(String clientIp) {
        String ip = StringUtils.defaultIfBlank(clientIp, "unknown");
        return checkLimit(CAPTCHA_IP_PREFIX + ip, CAPTCHA_IP_LIMIT, REGISTER_WINDOW)
                .flatMap(allowed -> {
                    if (!Boolean.TRUE.equals(allowed)) {
                        return Mono.just(ResultVO.<SliderCaptchaVO>fail(TOO_MANY_REQUESTS));
                    }
                    return Mono.fromCallable(SliderCaptcha::generate)
                            .subscribeOn(Schedulers.boundedElastic())
                            .flatMap(captcha -> {
                                String captchaId = UUID.randomUUID().toString();
                                String answer = captcha.targetX() + ":" + System.currentTimeMillis();
                                return reactiveRedisTemplate.opsForValue()
                                        .set(SLIDER_PREFIX + captchaId, answer, SLIDER_TTL)
                                        .map(ok -> ResultVO.ok(new SliderCaptchaVO(captchaId,
                                                captcha.backgroundBase64(), captcha.pieceBase64(),
                                                captcha.targetY(), SliderCaptcha.WIDTH,
                                                SliderCaptcha.HEIGHT, SliderCaptcha.PIECE_SIZE)));
                            });
                })
                .onErrorResume(Exception.class, e -> {
                    log.error("生成滑块验证码失败", e);
                    return Mono.just(ResultVO.<SliderCaptchaVO>fail("验证码生成失败"));
                });
    }

    /**
     * 滑块校验一次性消费：位置误差 TOLERANCE 像素内且拖动耗时超过下限才通过，
     * 通过后签发绑定 IP 的一次性登录票据
     */
    @Override
    public Mono<ResultVO<String>> verifySliderCaptcha(SliderVerifyReq req, String clientIp) {
        if (req == null || StringUtils.isBlank(req.captchaId())
                || req.x() < 0 || req.x() > SliderCaptcha.WIDTH - SliderCaptcha.PIECE_SIZE) {
            return Mono.just(ResultVO.<String>fail("请拖动滑块完成验证"));
        }
        return reactiveRedisTemplate.opsForValue().getAndDelete(SLIDER_PREFIX + req.captchaId())
                .flatMap(answer -> {
                    if (!matchSlider(answer, req.x())) {
                        return Mono.just(ResultVO.<String>fail("验证失败，请重试"));
                    }
                    String ticket = UUID.randomUUID().toString();
                    return reactiveRedisTemplate.opsForValue()
                            .set(SLIDER_TICKET_PREFIX + ticket, normalizeIp(clientIp), SLIDER_TTL)
                            .map(ok -> ResultVO.<String>ok(ticket));
                })
                .defaultIfEmpty(ResultVO.<String>fail("验证已过期，请重试"))
                .onErrorResume(Exception.class, e -> {
                    log.error("滑块验证失败: captchaId={}", req.captchaId(), e);
                    return Mono.just(ResultVO.<String>fail("验证失败，请重试"));
                });
    }

    private boolean matchSlider(String answer, int x) {
        try {
            String[] parts = answer.split(":");
            int targetX = Integer.parseInt(parts[0]);
            long createdAt = Long.parseLong(parts[1]);
            return System.currentTimeMillis() - createdAt >= SLIDER_MIN_DURATION_MS
                    && Math.abs(x - targetX) <= SliderCaptcha.TOLERANCE;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private Mono<Boolean> consumeSliderTicket(String ticket, String clientIp) {
        if (StringUtils.isBlank(ticket)) {
            return Mono.just(false);
        }
        return reactiveRedisTemplate.opsForValue().getAndDelete(SLIDER_TICKET_PREFIX + ticket)
                .map(ip -> ip.equals(normalizeIp(clientIp)))
                .defaultIfEmpty(false);
    }

    private Mono<ResultVO<AutoLoginRes>> createPortalUser(String username, String password) {
        return Mono.fromCallable(() -> {
                    PortalUserEntity user = new PortalUserEntity();
                    user.setPortalUserId("P" + UUID.randomUUID().toString().replace("-", "")
                            .substring(0, 16).toUpperCase());
                    user.setUsername(username);
                    user.setSalt(PasswordHasher.generateSalt());
                    user.setPassword(PasswordHasher.hash(password, user.getSalt()));
                    user.setNickname(username);
                    return user;
                })
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(portalUserRepository::save)
                .flatMap(saved -> buildPortalSession(buildPortalLoginUser(saved))
                        .map(sessionId -> {
                            log.info("门户注册成功: portalUserId={}", saved.getPortalUserId());
                            return ResultVO.ok(AutoLoginRes.newBuilder()
                                    .setToken(sessionId)
                                    .build());
                        }))
                // 并发注册同名：唯一索引兜底
                .onErrorResume(DuplicateKeyException.class,
                        e -> Mono.just(ResultVO.<AutoLoginRes>fail("用户名已存在")));
    }

    /**
     * 限流计数：首次计数设置窗口 TTL（窗口内不续期），计数超限返回 false
     */
    private Mono<Boolean> checkLimit(String key, long limit, Duration window) {
        return reactiveRedisTemplate.opsForValue().increment(key)
                .defaultIfEmpty(0L)
                .flatMap(count -> {
                    if (count == 1L) {
                        return reactiveRedisTemplate.expire(key, window).thenReturn(true);
                    }
                    return Mono.just(count <= limit);
                });
    }

    // ═══════════════════════════════════════════════════════════════
    //  二维码登录
    // ═══════════════════════════════════════════════════════════════

    @Override
    public Mono<ResultVO<QrCodeRes>> generateQrCode() {
        String qrCodeId = UUID.randomUUID().toString();
        return reactiveRedisTemplate.opsForValue()
                .set(QR_STATUS_PREFIX + qrCodeId, WAIT_SCAN, QR_TTL)
                .doOnNext(ok -> log.info("生成二维码: {}", qrCodeId))
                .map(ok -> ResultVO.ok(QrCodeRes.newBuilder()
                        .setQrCodeId(qrCodeId)
                        .setQrCodeContent(qrCodeId)
                        .setExpireTime(QR_CODE_EXPIRE_SECONDS)
                        .build()));
    }

    @Override
    public Mono<ResultVO<Void>> scanQrCode(ScanQrCodeReq req) {
        String qrCodeId = req.getQrCodeId();
        String userId = req.getLoginUser().getUserId();
        String statusKey = QR_STATUS_PREFIX + qrCodeId;
        return reactiveRedisTemplate.opsForValue().get(statusKey)
                .flatMap(currentStatus -> {
                    if (StringUtils.isBlank(currentStatus)) {
                        return Mono.just(ResultVO.<Void>fail("二维码已过期"));
                    }
                    if (!WAIT_SCAN.equals(currentStatus)) {
                        return Mono.just(ResultVO.<Void>fail("二维码状态异常"));
                    }
                    return processScan(qrCodeId, userId, statusKey);
                })
                .switchIfEmpty(Mono.just(ResultVO.<Void>fail("二维码已过期")));
    }

    private Mono<ResultVO<Void>> processScan(String qrCodeId, String userId, String statusKey) {
        return findUserById(userId)
                .flatMap(user -> {
                    if ("1".equals(user.getIsDisable())) {
                        return Mono.just(ResultVO.<Void>fail(ACCOUNT_DISABLED));
                    }
                    return reactiveRedisTemplate.delete(statusKey)
                            .flatMap(claimed -> {
                                if (!Long.valueOf(1L).equals(claimed)) {
                                    return Mono.just(ResultVO.<Void>fail("二维码已被扫描"));
                                }
                                return reactiveRedisTemplate.opsForValue().set(statusKey, SCANNED, QR_TTL)
                                        .then(reactiveRedisTemplate.opsForValue()
                                                .set(QR_USER_PREFIX + qrCodeId, userId, QR_TTL))
                                        .doOnSuccess(ok -> {
                                            qrCodeWebSocketHandler.sendQrCodeStatus(qrCodeId, SCANNED,
                                                    Map.of(USER_ID, userId, USERNAME, user.getUsername()));
                                            log.info("二维码已扫描: {}, 用户: {}", qrCodeId, userId);
                                        })
                                        .thenReturn(ResultVO.<Void>ok());
                            });
                })
                .switchIfEmpty(Mono.just(ResultVO.<Void>fail(NO_USER)));
    }

    @Override
    public Mono<ResultVO<Void>> confirmQrCode(ConfirmQrCodeReq req, String requesterId) {
        String qrCodeId = req.getQrCodeId();
        // 确认人身份只认网关注入的 X-User-Id，请求体 userId 可被伪造
        String userId = requesterId == null ? "" : requesterId.trim();
        if (userId.isEmpty()) {
            return Mono.just(ResultVO.fail(401, "缺少登录身份"));
        }
        String statusKey = QR_STATUS_PREFIX + qrCodeId;
        String userKey = QR_USER_PREFIX + qrCodeId;
        return reactiveRedisTemplate.opsForValue().get(statusKey)
                .flatMap(currentStatus -> {
                    if (StringUtils.isBlank(currentStatus)) {
                        return Mono.just(ResultVO.<Void>fail("二维码已过期"));
                    }
                    if (!SCANNED.equals(currentStatus)) {
                        return Mono.just(ResultVO.<Void>fail("请先扫描二维码"));
                    }
                    return reactiveRedisTemplate.opsForValue().get(userKey)
                            .flatMap(storedUserId -> {
                                if (!userId.equals(storedUserId)) {
                                    return Mono.just(ResultVO.<Void>fail("用户信息不匹配"));
                                }
                                return completeQrLogin(qrCodeId, userId, statusKey, userKey);
                            })
                            .switchIfEmpty(Mono.just(ResultVO.<Void>fail("二维码已过期")));
                })
                .switchIfEmpty(Mono.just(ResultVO.<Void>fail("二维码已过期")));
    }

    private Mono<ResultVO<Void>> completeQrLogin(String qrCodeId, String userId,
                                                 String statusKey, String userKey) {
        return findUserById(userId)
                .flatMap(user -> {
                    if ("1".equals(user.getIsDisable())) {
                        return Mono.just(ResultVO.<Void>fail(ACCOUNT_DISABLED));
                    }
                    LoginUser loginUser = buildLoginUser(user);
                    return buildSession(loginUser)
                            .flatMap(sessionId -> {
                                Map<String, String> claimData = Map.of(
                                        "sessionId", sessionId,
                                        USER_ID, loginUser.getUserId(),
                                        USERNAME, loginUser.getUsername());
                                return reactiveRedisTemplate.opsForValue()
                                        .set(QR_SESSION_PREFIX + qrCodeId,
                                                JSONUtil.toJsonStr(claimData), Duration.ofMinutes(5))
                                        .doOnSuccess(ok -> {
                                            // WebSocket 只发信号，不含敏感数据
                                            qrCodeWebSocketHandler.sendQrCodeStatus(qrCodeId, "CONFIRMED",
                                                    Map.of("qrCodeId", qrCodeId, "status", "CONFIRMED"));
                                            log.info("二维码已确认: {}, 用户: {}", qrCodeId, userId);
                                        })
                                        .then(reactiveRedisTemplate.delete(userKey))
                                        .then(reactiveRedisTemplate.delete(statusKey))
                                        .thenReturn(ResultVO.<Void>ok());
                            });
                })
                .switchIfEmpty(Mono.just(ResultVO.<Void>fail(NO_USER)));
    }

    // ═══════════════════════════════════════════════════════════════
    //  私有：登录核心
    // ═══════════════════════════════════════════════════════════════

    private Mono<ResultVO<AutoLoginRes>> doLogin(String authHeader, String clientIp) {
        if (StringUtils.isBlank(authHeader) || !authHeader.startsWith(BASIC_AUTH_PREFIX)) {
            return Mono.just(ResultVO.fail(401, "请先登录"));
        }
        String[] credentials = parseBasicAuth(authHeader);
        if (credentials.length < 2) {
            return Mono.just(ResultVO.fail(401, "凭证格式错误"));
        }
        String username = credentials[0];
        String password = credentials[1];
        String accountFailKey = FAIL_PREFIX + username;
        String ipFailKey = LOGIN_IP_FAIL_PREFIX + normalizeIp(clientIp);
        return isLoginBlocked(accountFailKey, ipFailKey)
                .flatMap(blocked -> {
                    if (Boolean.TRUE.equals(blocked)) {
                        return Mono.just(ResultVO.<AutoLoginRes>fail(TOO_MANY_REQUESTS));
                    }
                    return findUserById(username)
                            .flatMap(user -> {
                                if ("1".equals(user.getIsDisable())) {
                                    return Mono.just(ResultVO.<AutoLoginRes>fail(ACCOUNT_DISABLED));
                                }
                                return verifyAdminPasswordAsync(password, user)
                                        .flatMap(valid -> Boolean.TRUE.equals(valid)
                                                ? loginAdminSuccess(user, accountFailKey)
                                                : handleFailCount(accountFailKey, ipFailKey));
                            })
                            .switchIfEmpty(Mono.defer(() -> verifyDummy(password)
                                    .then(handleFailCount(accountFailKey, ipFailKey))));
                });
    }

    // ═══════════════════════════════════════════════════════════════
    //  私有：Session
    // ═══════════════════════════════════════════════════════════════

    /**
     * session JSON 直接存用户信息（无 JWT）。
     * 配套写家族指针（session:family:{familyId}）与活跃窗口（session:last:{sid}），
     * 轮换/宽限/盗用吊销由网关基于这三个键完成。
     * 键名/结构契约见 {@link SessionConstant} / {@link SessionInfo}（rivers-core 统一定义）。
     */
    private Mono<String> buildSession(LoginUser loginUser) {
        return buildSession(SessionInfo.create(loginUser.getUserId(), loginUser.getUsername(),
                UUID.randomUUID().toString()));
    }

    /**
     * 门户会话：realm=portal，网关据此拒绝其访问后台管理接口
     */
    private Mono<String> buildPortalSession(LoginUser loginUser) {
        return buildSession(SessionInfo.createPortal(loginUser.getUserId(), loginUser.getUsername(),
                UUID.randomUUID().toString()));
    }

    private Mono<String> buildSession(SessionInfo session) {
        String sessionId = UUID.randomUUID().toString();
        String familyId = session.familyId();
        String json = objectMapper.writeValueAsString(session);
        return reactiveRedisTemplate.opsForValue()
                .set(SessionConstant.session(sessionId), json, SessionConstant.SESSION_TTL)
                .then(reactiveRedisTemplate.opsForValue()
                        .set(SessionConstant.family(familyId), sessionId, SessionConstant.SESSION_TTL))
                .then(reactiveRedisTemplate.opsForValue()
                        .set(SessionConstant.active(sessionId), SessionConstant.ACTIVE_VALUE,
                                SessionConstant.ACTIVE_TTL))
                .thenReturn(sessionId);
    }

    // ═══════════════════════════════════════════════════════════════
    //  私有：辅助
    // ═══════════════════════════════════════════════════════════════

    private Mono<ResultVO<AutoLoginRes>> loginAdminSuccess(TimerUser user,
                                                           String accountFailKey) {
        return reactiveRedisTemplate.delete(accountFailKey)
                .then(buildSession(buildLoginUser(user)))
                .map(sessionId -> {
                    log.info("登录成功: userId={}", user.getUserId());
                    return ResultVO.ok(AutoLoginRes.newBuilder()
                            .setToken(sessionId)
                            .build());
                });
    }

    private static Mono<Boolean> verifyAdminPasswordAsync(String rawPassword, TimerUser user) {
        return Mono.fromCallable(() ->
                        PasswordHasher.verifySelfContained(rawPassword, user.getPassword()))
                .subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 用户不存在时也执行等代价的 PBKDF2 校验，避免通过响应时间枚举账号
     */
    private static Mono<Void> verifyDummy(String rawPassword) {
        return Mono.fromRunnable(() -> PasswordHasher.verifyDummy(rawPassword))
                .subscribeOn(Schedulers.boundedElastic())
                .then();
    }

    private LoginUser buildLoginUser(TimerUser user) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(user.getUserId());
        loginUser.setUsername(user.getUsername());
        return loginUser;
    }

    private LoginUser buildPortalLoginUser(PortalUserEntity user) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(user.getPortalUserId());
        loginUser.setUsername(user.getUsername());
        return loginUser;
    }

    private String[] parseBasicAuth(String authHeader) {
        String basicToken = CharSequenceUtil.subAfter(authHeader, BASIC_AUTH_PREFIX, false);
        if (StringUtils.isBlank(basicToken)) {
            return new String[0];
        }
        byte[] decoded = Base64.getDecoder().decode(basicToken);
        String[] parts = new String(decoded, StandardCharsets.UTF_8).split(":", 2);
        if (parts.length < 2
                || StringUtils.isBlank(parts[0])
                || StringUtils.isBlank(parts[1])) {
            return new String[0];
        }
        return parts;
    }

    private Mono<TimerUser> findUserById(String userId) {
        return timerUserRepository.findByUserIdAndIsDeleted(userId, NOT_DELETED);
    }

    private Mono<ResultVO<AutoLoginRes>> handleFailCount(String failKey, String ipFailKey) {
        return incrementWithWindow(failKey)
                .flatMap(fails -> incrementWithWindow(ipFailKey)
                        .map(ipFails -> fails >= FAIL_LIMIT || ipFails >= IP_FAIL_LIMIT
                                ? ResultVO.<AutoLoginRes>fail(TOO_MANY_REQUESTS)
                                : ResultVO.<AutoLoginRes>fail(BAD_CREDENTIALS)));
    }

    /**
     * 校验失败前先查计数：达到阈值直接拒绝，避免“只改提示语但仍继续校验密码”的伪限流
     */
    private Mono<Boolean> isLoginBlocked(String accountFailKey, String ipFailKey) {
        return Mono.zip(readCounter(accountFailKey), readCounter(ipFailKey))
                .map(tuple -> tuple.getT1() >= FAIL_LIMIT || tuple.getT2() >= IP_FAIL_LIMIT)
                .defaultIfEmpty(false);
    }

    private Mono<Long> readCounter(String key) {
        return reactiveRedisTemplate.opsForValue().get(key)
                .map(value -> {
                    try {
                        return Long.parseLong(value);
                    } catch (NumberFormatException e) {
                        return 0L;
                    }
                })
                .defaultIfEmpty(0L);
    }

    private Mono<Long> incrementWithWindow(String key) {
        return reactiveRedisTemplate.opsForValue().increment(key)
                .defaultIfEmpty(0L)
                .flatMap(count -> count == 1L
                        ? reactiveRedisTemplate.expire(key, Duration.ofHours(FAIL_WINDOW_HOURS))
                        .thenReturn(count)
                        : Mono.just(count));
    }

    private static String normalizeIp(String clientIp) {
        return StringUtils.defaultIfBlank(clientIp, "unknown");
    }
}
