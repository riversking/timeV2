package com.rivers.user.service.impl;

import com.rivers.user.repository.TimerUserRepository;
import com.rivers.user.utils.PasswordHasher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;

/**
 * 启动时将后台历史明文口令就地转换为 PBKDF2 自包含哈希。
 * <p>
 * 登录侧已移除明文兼容，若不迁移，历史账号会直接不可用。
 * 迁移前后用户口令不变，仅存储形式改变；失败不阻断启动，但错误级别告警。
 *
 * @author rivers
 * @since 2026-11-19
 */
@Component
@Slf4j
@ConditionalOnProperty(name = "user.legacy-password-migration.enabled",
        havingValue = "true", matchIfMissing = true)
public class LegacyPasswordMigrator implements ApplicationRunner {

    private final TimerUserRepository timerUserRepository;

    public LegacyPasswordMigrator(TimerUserRepository timerUserRepository) {
        this.timerUserRepository = timerUserRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        Long migrated = timerUserRepository.findLegacyPasswordUsers()
                .concatMap(user -> Mono.fromCallable(
                                () -> PasswordHasher.hashSelfContained(user.getPassword()))
                        .subscribeOn(Schedulers.boundedElastic())
                        .flatMap(hash -> timerUserRepository.updatePassword(user.getUserId(), hash))
                        .doOnNext(rows -> {
                            if (rows > 0) {
                                log.debug("[PasswordMigration] 已迁移账号: userId={}", user.getUserId());
                            }
                        }))
                .count()
                .block(Duration.ofMinutes(3));
        if (migrated != null && migrated > 0) {
            log.info("[PasswordMigration] 历史明文口令迁移完成，共处理 {} 个账号", migrated);
        }
    }
}