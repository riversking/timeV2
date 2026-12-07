package com.rivers.ai.service;

import com.rivers.ai.dto.SkillVO;
import com.rivers.ai.entity.AiSkillPref;
import com.rivers.ai.repository.AiSkillPrefRepository;
import com.rivers.core.vo.ResultVO;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 技能开关：按用户持久化启用状态，并在对话时计算应注入模型的工具集合。
 * 没有任何偏好记录时默认全部启用。
 */
@Service
public class SkillService {

    private final SkillCatalog catalog;

    private final AiSkillPrefRepository prefRepository;

    public SkillService(SkillCatalog catalog, AiSkillPrefRepository prefRepository) {
        this.catalog = catalog;
        this.prefRepository = prefRepository;
    }

    public Mono<List<SkillVO>> skillsOf(String userId) {
        if (!StringUtils.hasText(userId)) {
            return Mono.just(catalog.skills());
        }
        return prefsOf(userId).map(prefs -> catalog.skills().stream()
                .map(skill -> new SkillVO(skill.key(), skill.name(), skill.category(), skill.description(),
                        skill.examples(), prefs.getOrDefault(skill.key(), true)))
                .toList());
    }

    public Mono<Set<String>> enabledToolNames(String userId) {
        if (!StringUtils.hasText(userId)) {
            return Mono.just(catalog.allToolNames());
        }
        return prefsOf(userId).map(prefs -> {
            Set<String> tools = new HashSet<>(catalog.allToolNames());
            prefs.forEach((key, enabled) -> {
                if (!enabled) {
                    tools.removeAll(catalog.toolNamesOf(key));
                }
            });
            return tools;
        });
    }

    public Mono<ResultVO<Void>> toggle(String userId, String key, Boolean enabled) {
        if (!StringUtils.hasText(userId)) {
            return Mono.just(ResultVO.fail("未登录"));
        }
        if (!catalog.exists(key) || enabled == null) {
            return Mono.just(ResultVO.fail("参数错误"));
        }
        if (Boolean.TRUE.equals(enabled)) {
            return save(userId, key, true);
        }
        return skillsOf(userId).flatMap(skills -> {
            long enabledCount = skills.stream().filter(SkillVO::enabled).count();
            boolean currentlyEnabled = skills.stream().anyMatch(skill -> skill.key().equals(key) && skill.enabled());
            if (currentlyEnabled && enabledCount <= 1) {
                return Mono.just(ResultVO.<Void>fail("至少保留一个启用技能"));
            }
            return save(userId, key, false);
        });
    }

    private Mono<ResultVO<Void>> save(String userId, String key, boolean enabled) {
        return prefRepository.upsert(userId, key, enabled ? 1 : 0)
                .map(updated -> ResultVO.<Void>ok())
                .onErrorResume(e -> Mono.just(ResultVO.fail("保存失败")));
    }

    private Mono<Map<String, Boolean>> prefsOf(String userId) {
        return prefRepository.findByUserId(userId)
                .collectList()
                .map(list -> {
                    Map<String, Boolean> prefs = new HashMap<>();
                    for (AiSkillPref pref : list) {
                        prefs.put(pref.getSkillKey(), pref.getEnabled() != null && pref.getEnabled() == 1);
                    }
                    return prefs;
                });
    }
}