package com.rivers.ai.config;

import com.rivers.ai.client.MomentServerClient;
import com.rivers.ai.client.NbaServerClient;
import com.rivers.core.http.ProtoHttpClientFactory;
import com.rivers.moment.GetMySocialRes;
import com.rivers.nba.GetCurrentSeasonRes;
import com.rivers.nba.GetEspnTransactionTeamsRes;
import com.rivers.nba.GetEspnTransactionsRes;
import com.rivers.nba.GetGameCalendarRes;
import com.rivers.nba.GetGameDetailRes;
import com.rivers.nba.GetGamesRes;
import com.rivers.nba.GetNewsDetailRes;
import com.rivers.nba.GetNewsRes;
import com.rivers.nba.GetPlayerDetailRes;
import com.rivers.nba.GetPlayerSeasonStatsRes;
import com.rivers.nba.GetPlayerStatLeadersRes;
import com.rivers.nba.GetPlayersRes;
import com.rivers.nba.GetTeamSeasonStatsRes;
import com.rivers.nba.GetTeamStandingsRes;
import com.rivers.nba.GetTeamsRes;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * ai-server 声明式 HTTP 客户端注册：公共工厂（ProtoHttpClientFactory）负责
 * proto 编解码器、网关密钥与超时，这里只声明各客户端的 proto 响应类型。
 */
@Configuration
public class AiHttpClientConfig {

    @Bean
    public NbaServerClient nbaServerClient(ProtoHttpClientFactory factory) {
        return factory.create(NbaServerClient.class,
                GetGamesRes.class, GetGameCalendarRes.class, GetGameDetailRes.class,
                GetTeamStandingsRes.class, GetPlayerStatLeadersRes.class, GetTeamSeasonStatsRes.class,
                GetTeamsRes.class, GetCurrentSeasonRes.class, GetEspnTransactionTeamsRes.class,
                GetEspnTransactionsRes.class, GetPlayersRes.class, GetPlayerDetailRes.class,
                GetPlayerSeasonStatsRes.class, GetNewsRes.class, GetNewsDetailRes.class);
    }

    @Bean
    public MomentServerClient momentServerClient(ProtoHttpClientFactory factory) {
        return factory.create(MomentServerClient.class, GetMySocialRes.class);
    }
}