package com.github.russuav.cryptotradingbot.service;

import com.github.russuav.cryptotradingbot.api.client.BybitApiClient;
import com.github.russuav.cryptotradingbot.fetcher.KlineFetcher;
import com.github.russuav.cryptotradingbot.fetcher.TickerFetcher;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

class MarketServiceTest {

    TickerFetcher tickerFetcher = mock(TickerFetcher.class);
    KlineFetcher klineFetcher = mock(KlineFetcher.class);

    @Test
    void getLastPrice_returnsMinusOne_onNullBody() {
        try (MockedStatic<BybitApiClient> api = mockStatic(BybitApiClient.class)) {
            api.when(() -> BybitApiClient.getJson(anyString(), anyInt())).thenReturn(null);
            MarketService ms = new MarketService(tickerFetcher, klineFetcher);
            assertEquals(-1, ms.getLastPrice("BTCUSDT"));
        }
    }

    @Test
    void getLastPrice_returnsMinusOne_onRetCodeNotZero() {
        String bad = "{\"retCode\":10001,\"retMsg\":\"Param error\"}";
        try (MockedStatic<BybitApiClient> api = mockStatic(BybitApiClient.class)) {
            api.when(() -> BybitApiClient.getJson(anyString(), anyInt())).thenReturn(bad);
            MarketService ms = new MarketService(tickerFetcher, klineFetcher);
            assertEquals(-1, ms.getLastPrice("BTCUSDT"));
        }
    }

    @Test
    void getLastPrice_parsesValidJson() {
        // CHECKSTYLE:OFF
        String ok = """
        {
        "retCode":0,"result":{
        "list":[
        {
        "lastPrice":"180000.5"}]}}
        """;
        // CHECKSTYLE:ON

        try (MockedStatic<BybitApiClient> api = mockStatic(BybitApiClient.class)) {
            api.when(() -> BybitApiClient.getJson(anyString(), anyInt())).thenReturn(ok);
            MarketService ms = new MarketService(tickerFetcher, klineFetcher);
            assertEquals(180000.5, ms.getLastPrice("BTCUSDT"));
        }
    }
}