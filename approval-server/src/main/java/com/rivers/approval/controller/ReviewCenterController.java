package com.rivers.approval.controller;

import com.rivers.approval.service.impl.ReviewCenterService;

import com.rivers.approval.record.ReviewPageRes;

import com.rivers.approval.record.ReviewPageReq;

import com.rivers.approval.record.BatchTaskRes;

import com.rivers.approval.record.BatchTaskReq;

import com.rivers.core.vo.ResultVO;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * <p>
 * 动态审核中心：待审分页 + 批量认领/通过/驳回。
 * 操作人身份只认网关注入的 X-User-Id，请求体不传用户身份。
 * </p>
 *
 * @author rivers
 * @since 2026-11-17
 */
@RestController
@RequestMapping("/flow/review")
@Slf4j
public class ReviewCenterController {

    private static final String DEFINITION_KEY = "moment_publish";

    private final ReviewCenterService reviewCenterService;

    /** 允许查看全部待审的管理员用户ID，逗号分隔；为空则只能看我的待审 */
    @Value("${approval.review.managers:}")
    private String managers;

    public ReviewCenterController(ReviewCenterService reviewCenterService) {
        this.reviewCenterService = reviewCenterService;
    }

    @PostMapping("page")
    public Mono<ResultVO<ReviewPageRes>> page(
            @RequestBody ReviewPageReq req,
            @RequestHeader(value = "X-User-Id", required = false) String userId) {
        String operatorId = StringUtils.trimToEmpty(userId);
        if (operatorId.isEmpty()) {
            return Mono.just(ResultVO.<ReviewPageRes>fail(401, "缺少登录身份"));
        }
        String scope = StringUtils.defaultIfBlank(req.scope(), "MINE").toUpperCase();
        if ("ALL".equals(scope) && !canViewAll(operatorId)) {
            return Mono.just(ResultVO.<ReviewPageRes>fail(403, "无全部待审权限"));
        }
        return reviewCenterService.page(req, operatorId, DEFINITION_KEY).map(ResultVO::ok);
    }

    @PostMapping("claim")
    public Mono<ResultVO<BatchTaskRes>> claim(
            @RequestBody BatchTaskReq req,
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Name", required = false) String userName) {
        String operatorId = StringUtils.trimToEmpty(userId);
        if (operatorId.isEmpty()) {
            return Mono.just(ResultVO.<BatchTaskRes>fail(401, "缺少登录身份"));
        }
        return reviewCenterService.batchClaim(req, operatorId, decodeUserName(userName), DEFINITION_KEY)
                .map(ResultVO::ok);
    }

    @PostMapping("approve")
    public Mono<ResultVO<BatchTaskRes>> approve(
            @RequestBody BatchTaskReq req,
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Name", required = false) String userName) {
        String operatorId = StringUtils.trimToEmpty(userId);
        if (operatorId.isEmpty()) {
            return Mono.just(ResultVO.<BatchTaskRes>fail(401, "缺少登录身份"));
        }
        return reviewCenterService.batchApprove(req, operatorId, decodeUserName(userName), DEFINITION_KEY)
                .map(ResultVO::ok);
    }

    @PostMapping("reject")
    public Mono<ResultVO<BatchTaskRes>> reject(
            @RequestBody BatchTaskReq req,
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Name", required = false) String userName) {
        String operatorId = StringUtils.trimToEmpty(userId);
        if (operatorId.isEmpty()) {
            return Mono.just(ResultVO.<BatchTaskRes>fail(401, "缺少登录身份"));
        }
        if (StringUtils.isBlank(req.comment())) {
            return Mono.just(ResultVO.<BatchTaskRes>fail(400, "驳回原因不能为空"));
        }
        return reviewCenterService.batchReject(req, operatorId, decodeUserName(userName), DEFINITION_KEY)
                .map(ResultVO::ok);
    }

    private boolean canViewAll(String userId) {
        return Arrays.stream(StringUtils.defaultString(managers).split(","))
                .map(StringUtils::trim)
                .filter(StringUtils::isNotEmpty)
                .anyMatch(userId::equals);
    }

    private String decodeUserName(String raw) {
        if (StringUtils.isBlank(raw)) {
            return "";
        }
        return URLDecoder.decode(raw, StandardCharsets.UTF_8);
    }
}