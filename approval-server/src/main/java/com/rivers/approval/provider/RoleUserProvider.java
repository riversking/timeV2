package com.rivers.approval.provider;

import reactor.core.publisher.Mono;

import java.util.List;

/**
 * 角色用户解析 SPI：审批人表达式 {@code ${role:CODE}} 的取值通道。
 *
 * @author rivers
 * @since 2026-11-17
 */
public interface RoleUserProvider {

    /**
     * 查询角色下的用户ID列表（保序去重）。
     */
    Mono<List<String>> usersOfRole(String roleCode);
}