package com.rivers.user.controller;

import com.rivers.core.vo.ResultVO;
import com.rivers.proto.PortalUserPageReq;
import com.rivers.proto.PortalUserPageRes;
import com.rivers.proto.SavePortalUserReq;
import com.rivers.proto.UpdatePortalUserStatusReq;
import com.rivers.user.service.IPortalUserService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * 门户用户管理（后台）
 *
 * @author xx
 * @since 2026-11-06
 */
@RestController
@RequestMapping("portal/user")
public class PortalUserController {

    private final IPortalUserService portalUserService;

    public PortalUserController(IPortalUserService portalUserService) {
        this.portalUserService = portalUserService;
    }

    @PostMapping("getPortalUserPage")
    public Mono<ResultVO<PortalUserPageRes>> getPortalUserPage(@RequestBody PortalUserPageReq req) {
        return portalUserService.getPortalUserPage(req);
    }

    @PostMapping("savePortalUser")
    public Mono<ResultVO<Void>> savePortalUser(@RequestBody SavePortalUserReq req) {
        return portalUserService.savePortalUser(req);
    }

    @PostMapping("updatePortalUserStatus")
    public Mono<ResultVO<Void>> updatePortalUserStatus(@RequestBody UpdatePortalUserStatusReq req) {
        return portalUserService.updatePortalUserStatus(req);
    }
}
