package com.github.russuav.cryptotradingbot.api.info;

import com.github.russuav.cryptotradingbot.api.client.BybitApiClient;
import com.github.russuav.cryptotradingbot.model.SymbolTradingLimits;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.AdditionalMatchers.not;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mockStatic;

class BybitLimitsServiceTest {

    @Test
    void getLimitsWithRetries_loadsOnMiss_andReturns() {
        // CHECKSTYLE:OFF
        String page1 = """
        {
          "retCode": 0,
          "result": {
            "list": [
              {
                "symbol": "BTCUSDT",
                "lotSizeFilter": {
                  "maxMktOrderQty": "100",
                  "qtyStep": "0.001"
                },
                "priceFilter": {
                  "tickSize": "0.1"
                }
              }
            ],
            "nextPageCursor": "CURSOR_2"
          }
        }""";

        String page2 = """
        {
          "retCode": 0,
          "result": {
            "list": [
              {
                "symbol": "ETHUSDT",
                "lotSizeFilter": {
                  "maxOrderQty": "500",
                  "qtyStep": "0.01"
                },
                "priceFilter": {
                  "tickSize": "0.01"
                }
              }
            ],
            "nextPageCursor": ""
          }
        }""";
        // CHECKSTYLE:ON


        try (MockedStatic<BybitApiClient> api = mockStatic(BybitApiClient.class)) {
            api.when(() -> BybitApiClient.getJson(contains("cursor=CURSOR_2"), anyInt())).thenReturn(page2);
            api.when(() -> BybitApiClient.getJson(not(contains("cursor=")), anyInt())).thenReturn(page1);

            BybitLimitsService svc = new BybitLimitsService();
            SymbolTradingLimits btc = svc.getLimitsWithRetries("BTCUSDT", 2);
            assertNotNull(btc);
            assertEquals("BTCUSDT", btc.getSymbol());
            assertEquals(0.1, btc.getTickSize(), 1e-9);
            assertEquals(0.001, btc.getQtyStep(), 1e-9);
        }
    }
}