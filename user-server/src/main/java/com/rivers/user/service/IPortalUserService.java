package com.rivers.user.service;

import com.rivers.core.vo.ResultVO;
import com.rivers.proto.DiscoverPortalUserReq;
import com.rivers.proto.DiscoverPortalUserRes;
import com.rivers.proto.PortalProfileRes;
import com.rivers.proto.PortalUserPageReq;
import com.rivers.proto.PortalUserPageRes;
import com.rivers.proto.SavePortalUserReq;
import com.rivers.proto.UpdatePortalUserStatusReq;
import reactor.core.publisher.Mono;

/**
 * 门户用户管理（后台）
 *
 * @author xx
 * @since 2026-11-06
 */
public interface IPortalUserService {

    Mono<ResultVO<PortalUserPageRes>> getPortalUserPage(PortalUserPageReq req);

    /**
     * 当前登录门户用户的资料（个人主页）
     */
    Mono<ResultVO<PortalProfileRes>> getPortalProfile(String portalUserId);

    /**
     * 发现用户（C 端）：排除自己与禁用账号，支持关键字分页
     */
    Mono<ResultVO<DiscoverPortalUserRes>> discoverPortalUsers(DiscoverPortalUserReq req, String currentUserId);

    /**
     * 更新当前用户球衣号码（0-99）
     */
    Mono<ResultVO<Void>> updatePortalJersey(int jerseyNumber, String portalUserId);

    Mono<ResultVO<Void>> savePortalUser(SavePortalUserReq req);

    Mono<ResultVO<Void>> updatePortalUserStatus(UpdatePortalUserStatusReq req);
}
