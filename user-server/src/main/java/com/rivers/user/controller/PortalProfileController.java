package com.rivers.user.controller;

import com.rivers.core.vo.ResultVO;
import com.rivers.proto.DiscoverPortalUserReq;
import com.rivers.proto.DiscoverPortalUserRes;
import com.rivers.proto.PortalProfileRes;
import com.rivers.proto.UpdatePortalJerseyReq;
import com.rivers.user.service.IPortalUserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * 门户个人资料（个人主页）
 *
 * @author xx
 * @since 2026-11-07
 */
@RestController
@RequestMapping("portal")
public class PortalProfileController {

    private final IPortalUserService portalUserService;

    public PortalProfileController(IPortalUserService portalUserService) {
        this.portalUserService = portalUserService;
    }

    @GetMapping("me")
    public Mono<ResultVO<PortalProfileRes>> me(
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId) {
        // 只能查看本人资料：身份由网关注入，忽略客户端 query 参数
        return portalUserService.getPortalProfile(headerUserId);
    }

    /**
     * 发现用户：门户登录用户可搜索其他门户用户（排除自己/禁用）
     */
    @PostMapping("discover")
    public Mono<ResultVO<DiscoverPortalUserRes>> discover(
            @RequestBody DiscoverPortalUserReq req,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId) {
        return portalUserService.discoverPortalUsers(req, headerUserId);
    }

    /**
     * 选择球衣号码（0-99），loginUser 由网关注入
     */
    @PostMapping("jersey")
    public Mono<ResultVO<Void>> updateJersey(@RequestBody UpdatePortalJerseyReq req) {
        return portalUserService.updatePortalJersey(req.getJerseyNumber(),
                req.getLoginUser().getUserId());
    }
}
