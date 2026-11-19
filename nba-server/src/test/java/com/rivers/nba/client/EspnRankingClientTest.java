package com.rivers.nba.client;

import com.rivers.core.client.WebClientUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * 分页拉取失败必须整体失败：调用方据此放弃整季替换，避免把残页写入库。
 */
@ExtendWith(MockitoExtension.class)
class EspnRankingClientTest {

    private static final String FIRST_PAGE = "{\"pagination\":{\"pages\":2},\"athletes\":[]}";
    private static final String SINGLE_PAGE = "{\"pagination\":{\"pages\":1},\"athletes\":[]}";

    @Mock
    private WebClientUtil webClientUtil;

    @Test
    void anyPageFailureFailsWholeFetch() {
        when(webClientUtil.get(anyString())).thenAnswer(invocation -> {
            String url = invocation.getArgument(0);
            if (url.endsWith("page=1")) {
                return Mono.just(FIRST_PAGE);
            }
            return Mono.error(new IllegalStateException("page 2 down"));
        });

        EspnRankingClient client = new EspnRankingClient(webClientUtil);

        StepVerifier.create(client.fetchPlayerStats(2027, 2))
                .expectError(IllegalStateException.class)
                .verify();
    }

    @Test
    void singlePageSuccessReturnsRows() {
        when(webClientUtil.get(anyString())).thenReturn(Mono.just(SINGLE_PAGE));

        EspnRankingClient client = new EspnRankingClient(webClientUtil);

        StepVerifier.create(client.fetchPlayerStats(2027, 2))
                .assertNext(rows -> org.junit.jupiter.api.Assertions.assertTrue(rows.isEmpty()))
                .verifyComplete();
    }
}