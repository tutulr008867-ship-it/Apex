package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.market.MarketDataRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("AI Trading Center", appName)
    val googleAppIdRes =
      context.resources.getIdentifier("google_app_id", "string", context.packageName)
    if (googleAppIdRes != 0) {
      val options = com.google.firebase.FirebaseOptions.fromResource(context)
      assertNotNull("FirebaseOptions must be bundled from google-services.json", options)
    }
  }

  @Test
  fun marketParsers_parseSwissquoteCoinbaseAndKrakenPayloads() {
    val swissquoteJson = """
      [
        {
          "symbol": "XAU/USD",
          "ts": 1718000000000,
          "spreadProfilePrices": [
            { "spreadProfile": "Standard", "bid": 3669.68, "ask": 3669.88 }
          ]
        }
      ]
    """.trimIndent()
    val xauTick = MarketDataRepository.parseSwissquoteBbo(swissquoteJson)
    assertNotNull(xauTick)
    assertEquals(3669.68, xauTick!!.bid, 0.001)
    assertEquals(3669.88, xauTick.ask, 0.001)
    assertEquals(3669.78, xauTick.last, 0.001)

    val coinbaseWsJson = """
      {
        "type": "ticker",
        "product_id": "BTC-USD",
        "price": "59272.73",
        "best_bid": "59270.10",
        "best_ask": "59273.50",
        "open_24h": "58000.00",
        "high_24h": "59550.00",
        "low_24h": "57900.00",
        "volume_24h": "12450.5"
      }
    """.trimIndent()
    val cbWs = MarketDataRepository.parseCoinbaseWsTicker(coinbaseWsJson)
    assertNotNull(cbWs)
    assertEquals("BTC-USD", cbWs!!.first)
    assertEquals(59272.73, cbWs.second.last, 0.01)
    assertEquals(59270.10, cbWs.second.bid, 0.01)
    assertTrue((cbWs.second.changePct ?: 0.0) > 2.0)

    val coinbaseCandlesJson = """
      [
        [1700000300, 59100.0, 59300.0, 59150.0, 59272.73, 12.5],
        [1700000000, 59000.0, 59200.0, 59050.0, 59150.0, 10.2]
      ]
    """.trimIndent()
    val cbBars = MarketDataRepository.parseCoinbaseCandles(coinbaseCandlesJson)
    assertEquals(2, cbBars.size)
    assertTrue(cbBars[0].timestampMs < cbBars[1].timestampMs)
    assertEquals(59272.73, cbBars[1].close, 0.01)

    val krakenJson = """
      {
        "error": [],
        "result": {
          "XXBTZUSD": {
            "a": ["59280.00", "1", "1.0"],
            "b": ["59275.00", "2", "2.0"],
            "c": ["59278.00", "0.1"],
            "v": ["100.0", "2500.0"],
            "l": ["58500.0", "58400.0"],
            "h": ["59500.0", "59600.0"],
            "o": "58900.0"
          }
        }
      }
    """.trimIndent()
    val krakenMap = MarketDataRepository.parseKrakenTickers(krakenJson)
    val btcKraken = MarketDataRepository.matchKrakenResultForPair(krakenMap, "XBTUSD")
    assertNotNull(btcKraken)
    assertEquals(59275.0, btcKraken!!.bid, 0.01)
    assertEquals(59280.0, btcKraken.ask, 0.01)
  }

  @Test
  fun firebaseConfigImporter_parsesAndValidatesGoogleServicesJson() {
    val sampleJson = """
      {
        "project_info": {
          "project_number": "1234567890",
          "project_id": "sample-trading-project",
          "storage_bucket": "sample-trading-project.firebasestorage.app"
        },
        "client": [
          {
            "client_info": {
              "mobilesdk_app_id": "1:1234567890:android:abcdef123456",
              "android_client_info": {
                "package_name": "com.aistudio.aitrading.vqrmzt"
              }
            },
            "api_key": [
              { "current_key": "synthetic-test-placeholder-key" }
            ]
          }
        ]
      }
    """.trimIndent()

    val parsed = com.example.ai.FirebaseConfigImporter.parseGoogleServicesJson(
      sampleJson,
      "com.aistudio.aitrading.vqrmzt"
    )
    assertEquals("sample-trading-project", parsed.projectId)
    assertEquals("1:1234567890:android:abcdef123456", parsed.applicationId)
    assertEquals("synthetic-test-placeholder-key", parsed.apiKey)
    assertEquals("1234567890", parsed.gcmSenderId)
  }

  @Test
  fun directGeminiRestHelpers_buildSchemaAndExtractText() {
    val reqBody = com.example.ai.AgentOrchestratorRepository.buildDirectGeminiRequestJson(
      prompt = "Analyze BTCUSDT",
      thinkingLevel = "LOW"
    )
    val reqJson = org.json.JSONObject(reqBody)
    val genConfig = reqJson.getJSONObject("generationConfig")
    assertEquals("application/json", genConfig.getString("responseMimeType"))
    assertEquals("LOW", genConfig.getJSONObject("thinkingConfig").getString("thinkingLevel"))

    val respPayload = """
      {
        "candidates": [
          {
            "content": {
              "parts": [
                { "thought": true, "text": "internal thought" },
                { "text": "{\"finalAction\":\"BUY\",\"finalConfidence\":78}" }
              ]
            }
          }
        ]
      }
    """.trimIndent()
    val extracted = com.example.ai.AgentOrchestratorRepository.extractDirectGeminiResponseText(respPayload)
    assertEquals("{\"finalAction\":\"BUY\",\"finalConfidence\":78}", extracted)
  }
}
