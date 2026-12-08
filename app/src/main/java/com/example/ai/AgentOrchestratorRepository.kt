package com.example.ai

import android.content.Context
import android.util.Log
import com.example.model.AgentRole
import com.example.model.AiAgentReport
import com.example.model.BacktestReport
import com.example.model.MarketQuote
import com.example.model.OpenPosition
import com.example.model.RiskSettings
import com.example.model.SignalAction
import com.example.model.TechnicalSnapshot
import com.example.model.TradingSignal
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "AgentOrchestrator"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class MultiAgentConsensusOutput(
    val reports: List<AiAgentReport>,
    val chiefSummary: String,
    val signal: TradingSignal
)

private class DirectGeminiHttpException(
    val code: Int,
    override val message: String
) : Exception(message)

class AgentOrchestratorRepository(
    context: Context
) {
    private val appContext = context.applicationContext

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val agentReportItemSchema = Schema.obj(
        properties = mapOf(
            "agentIndex" to Schema.integer(description = "1 to 11"),
            "stance" to Schema.enumeration(
                values = listOf("BUY", "SELL", "HOLD", "NO_TRADE"),
                description = "Agent trading stance"
            ),
            "confidence" to Schema.integer(description = "Confidence 0 to 100 grounded in data"),
            "summary" to Schema.string(description = "Concise 1-2 sentence analysis from this agent"),
            "keyMetric" to Schema.string(description = "Short metric badge e.g. RSI 64.2 or R/R 1:2.8")
        )
    )

    private val consensusSchema = Schema.obj(
        properties = mapOf(
            "finalAction" to Schema.enumeration(
                values = listOf("BUY", "SELL", "HOLD", "NO_TRADE"),
                description = "Chief AI Trading Agent final consensus action"
            ),
            "finalConfidence" to Schema.integer(description = "Overall consensus confidence 0 to 100"),
            "marketDirection" to Schema.string(description = "Bullish, Bearish, or Neutral"),
            "technicalExplanation" to Schema.string(description = "Detailed technical consensus explanation"),
            "fundamentalNewsImpact" to Schema.string(description = "Macro, fundamental, and news risk assessment"),
            "invalidationConditions" to Schema.string(description = "Exact price or indicator condition that invalidates the setup"),
            "chiefSummary" to Schema.string(description = "Executive synthesis combining all 11 agents"),
            "agents" to Schema.array(
                items = agentReportItemSchema,
                description = "Exactly 11 specialized agent reports ordered 1 through 11"
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = consensusSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private suspend fun callDirectGeminiModel(
        apiKey: String,
        modelName: String,
        prompt: String,
        thinkingLevel: String?
    ): String = withContext(Dispatchers.IO) {
        val cleanedKey = apiKey.trim()
        val bodyJson = buildDirectGeminiRequestJson(prompt, thinkingLevel)
        val endpoints = if (cleanedKey.startsWith("AQ.")) {
            listOf(
                "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent",
                "https://aiplatform.googleapis.com/v1/publishers/google/models/$modelName:generateContent"
            )
        } else {
            listOf(
                "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent"
            )
        }

        var lastError: DirectGeminiHttpException? = null
        for ((idx, endpoint) in endpoints.withIndex()) {
            val request = Request.Builder()
                .url(endpoint)
                .addHeader("x-goog-api-key", cleanedKey)
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            httpClient.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    return@withContext extractDirectGeminiResponseText(raw)
                }
                val apiMsg = runCatching {
                    JSONObject(raw).optJSONObject("error")?.optString("message")
                }.getOrNull().orEmpty().ifBlank { "HTTP ${resp.code}" }
                val err = DirectGeminiHttpException(resp.code, apiMsg)
                lastError = err
                val canTryNextEndpoint = idx < endpoints.lastIndex && (resp.code == 401 || resp.code == 403 || resp.code == 404)
                if (!canTryNextEndpoint) {
                    throw err
                }
            }
        }
        throw (lastError ?: DirectGeminiHttpException(500, "Gemini request failed"))
    }

    private suspend fun runDirectGeminiWithFallback(apiKey: String, prompt: String): String {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                callDirectGeminiModel(
                    apiKey = apiKey,
                    modelName = PRIMARY_MODEL,
                    prompt = prompt,
                    thinkingLevel = "LOW"
                )
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Direct primary model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: DirectGeminiHttpException) {
            if (e.code == 401 || e.code == 403) {
                throw IllegalStateException("Invalid or unauthorized Gemini API key: ${e.message}")
            }
            val msgLower = e.message.lowercase()
            val canFallback = e.code == 404 ||
                e.code == 429 ||
                e.code >= 500 ||
                (e.code == 400 && ("not found" in msgLower || "unsupported" in msgLower || "thinking" in msgLower))
            if (!canFallback) {
                throw IllegalStateException("Gemini API error (${e.code}): ${e.message}")
            }
            Log.w(TAG, "Direct primary model failed (${e.code}); falling back", e)
        } catch (e: IOException) {
            Log.w(TAG, "Direct primary network error; falling back", e)
        }

        return withTimeout(FALLBACK_TIMEOUT_MS) {
            try {
                callDirectGeminiModel(
                    apiKey = apiKey,
                    modelName = FALLBACK_MODEL,
                    prompt = prompt,
                    thinkingLevel = "MINIMAL"
                )
            } catch (e: DirectGeminiHttpException) {
                if (e.code == 400 && "thinking" in e.message.lowercase()) {
                    callDirectGeminiModel(
                        apiKey = apiKey,
                        modelName = FALLBACK_MODEL,
                        prompt = prompt,
                        thinkingLevel = null
                    )
                } else {
                    throw IllegalStateException("Gemini API error (${e.code}): ${e.message}")
                }
            }
        }
    }

    suspend fun evaluateElevenAgents(
        quote: MarketQuote,
        technical: TechnicalSnapshot,
        riskSettings: RiskSettings,
        openPositions: List<OpenPosition>,
        accountEquity: Double,
        dailyPnl: Double,
        isEmergencyStopped: Boolean,
        latestBacktest: BacktestReport?,
        geminiApiKey: String = ""
    ): MultiAgentConsensusOutput {
        val cleanedKey = geminiApiKey.trim()
        val useDirectKey = cleanedKey.isNotEmpty()

        if (!useDirectKey) {
            val wasEmpty = FirebaseApp.getApps(appContext).isEmpty()
            FirebaseConfigImporter.ensureFirebaseInitialized(appContext)
                ?: throw IllegalStateException(
                    "AI Agents need a Gemini API Key (no google-services.json required) or google-services.json. Tap 'Enter Gemini API Key' below."
                )
            if (wasEmpty) {
                configureAppCheck(appContext, null)
            }
        }

        val dailyLossPct = if (accountEquity > 0) (-dailyPnl / accountEquity) * 100.0 else 0.0
        val riskVetoReasons = buildList {
            if (isEmergencyStopped) add("Emergency STOP ALL is active")
            if (quote.isStale) add("Market feed is stale")
            if (openPositions.size >= riskSettings.maxOpenPositions) {
                add("Max open positions (${riskSettings.maxOpenPositions}) reached")
            }
            if (dailyLossPct >= riskSettings.maxDailyLossPct) {
                add("Max daily loss limit (${riskSettings.maxDailyLossPct}%) reached")
            }
            if (openPositions.any { it.symbol == quote.spec.symbol }) {
                add("Duplicate open position guard active for ${quote.spec.symbol}")
            }
        }

        val prompt = buildString {
            appendLine("You are the 11-Agent Collaboration Engine inside AI Trading Command Center.")
            appendLine("Analyze ONLY the provided real market telemetry and return calibrated, honest JSON.")
            appendLine("Never promise guaranteed profits. If conditions are unclear or Risk Management flags a veto, choose HOLD or NO_TRADE.")
            appendLine()
            appendLine("=== LIVE MARKET QUOTE ===")
            appendLine("Symbol: ${quote.spec.symbol} (${quote.spec.displayName}, ${quote.spec.category.label})")
            appendLine("Source: ${quote.sourceLabel} | Stale: ${quote.isStale}")
            appendLine("Last: ${quote.lastPrice} | Bid: ${quote.bid} | Ask: ${quote.ask} | 24h Change: ${"%.2f".format(quote.change24hPct)}%")
            appendLine()
            appendLine("=== TECHNICAL SNAPSHOT (${technical.timeframe.label}) — 26 INDICATORS ===")
            appendLine("RSI(14): ${"%.2f".format(technical.rsi14)} | MACD: ${"%.4f".format(technical.macdLine)} / Sig: ${"%.4f".format(technical.macdSignal)} / Hist: ${"%.4f".format(technical.macdHistogram)}")
            appendLine("EMA9/21/26/50/200: ${"%.4f".format(technical.ema9Series.last())} / ${"%.4f".format(technical.ema21Series.last())} / ${"%.4f".format(technical.ema26Series.lastOrNull() ?: technical.ema21Series.last())} / ${"%.4f".format(technical.ema50Series.last())} / ${"%.4f".format(technical.ema200)}")
            appendLine("SMA20/50/100: ${"%.4f".format(technical.sma20)} / ${"%.4f".format(technical.sma50)} / ${"%.4f".format(technical.sma100)} | VWAP: ${"%.4f".format(technical.vwap)}")
            appendLine("Bollinger: ${"%.4f".format(technical.bbLower)}..${"%.4f".format(technical.bbUpper)} | Keltner: ${"%.4f".format(technical.keltnerLower)}..${"%.4f".format(technical.keltnerUpper)} | Donchian: ${"%.4f".format(technical.donchianLower)}..${"%.4f".format(technical.donchianUpper)}")
            appendLine("ATR(14): ${"%.4f".format(technical.atr14)} | Stoch K/D: ${"%.1f".format(technical.stochK)}/${"%.1f".format(technical.stochD)} | StochRSI: ${"%.1f".format(technical.stochRsi14)} | ADX(14): ${"%.1f".format(technical.adx14)}")
            appendLine("CCI(20): ${"%.1f".format(technical.cci20)} | Williams%R: ${"%.1f".format(technical.williamsR14)} | MFI(14): ${"%.1f".format(technical.mfi14)} | CMF(20): ${"%.3f".format(technical.cmf20)} | ROC(12): ${"%.2f".format(technical.roc12)}% | OBV Bullish: ${technical.obvBullish}")
            appendLine("Supertrend: ${if (technical.supertrendBullish) "UP" else "DOWN"} (${"%.4f".format(technical.supertrendLevel)}) | Ichimoku: ${technical.ichimokuBias} | SAR: ${if (technical.parabolicSarBullish) "Bull" else "Bear"} (${"%.4f".format(technical.parabolicSar)}) | Pivot P/R1/S1: ${"%.4f".format(technical.pivotP)}/${"%.4f".format(technical.pivotR1)}/${"%.4f".format(technical.pivotS1)}")
            appendLine("Pattern: ${technical.candlestickPattern} | Structure: ${technical.marketStructure}")
            appendLine("Liquidity: ${technical.liquidityZone} | Volume: ${technical.volumeProfile}")
            appendLine("Supports: ${technical.supportLevels} | Resistances: ${technical.resistanceLevels}")
            appendLine("Deterministic Consensus: ${technical.consensusAction.name} (${technical.consensusConfidence}%), R/R 1:${"%.1f".format(technical.riskRewardRatio)}")
            appendLine("Entry Zone: ${technical.recommendedEntryLow} - ${technical.recommendedEntryHigh}, SL: ${technical.recommendedStopLoss}, TP1/2/3: ${technical.tp1} / ${technical.tp2} / ${technical.tp3}")
            appendLine()
            appendLine("=== RISK & ACCOUNT STATE ===")
            appendLine("Equity: $$accountEquity | Risk/Trade: ${riskSettings.riskPerTradePct}% | Open Positions: ${openPositions.size}/${riskSettings.maxOpenPositions}")
            appendLine("Daily Loss %: ${"%.2f".format(dailyLossPct)}% / Max ${riskSettings.maxDailyLossPct}%")
            appendLine("Risk Veto Flags: ${if (riskVetoReasons.isEmpty()) "NONE" else riskVetoReasons.joinToString("; ")}")
            latestBacktest?.let {
                appendLine("Latest Backtest (${it.symbol} ${it.timeframe.label}): ${it.simulationsCount} sims, WinRate=${"%.1f".format(it.winRatePct)}%, PF=${"%.2f".format(it.profitFactor)}, MaxDD=${"%.1f".format(it.maxDrawdownPct)}%")
            }
            appendLine()
            appendLine("=== REQUIRED 11 AGENTS (index 1..11) ===")
            AgentRole.entries.forEach { role ->
                appendLine("${role.index}. ${role.title} - ${role.specialty}")
            }
        }

        val jsonString = if (useDirectKey) {
            runDirectGeminiWithFallback(cleanedKey, prompt)
        } else {
            runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI agents returned an empty response.")
        }

        val root = JSONObject(jsonString)
        val rawAction = parseAction(root.optString("finalAction", technical.consensusAction.name))
        val rawConfidence = root.optInt("finalConfidence", technical.consensusConfidence).coerceIn(10, 96)
        val marketDirection = root.optString("marketDirection", technical.trendDirection)
        val techExplanation = root.optString("technicalExplanation", technical.technicalSummary)
        val fundamentalImpact = root.optString("fundamentalNewsImpact", "Macro and session liquidity within normal parameters.")
        val invalidation = root.optString("invalidationConditions", technical.invalidationCondition)
        val chiefSummary = root.optString("chiefSummary", techExplanation)

        val agentsJson = root.optJSONArray("agents")
        val parsedReports = AgentRole.entries.map { role ->
            var matched: JSONObject? = null
            if (agentsJson != null) {
                for (i in 0 until agentsJson.length()) {
                    val obj = agentsJson.optJSONObject(i) ?: continue
                    if (obj.optInt("agentIndex") == role.index) {
                        matched = obj
                        break
                    }
                }
            }
            val isRiskVeto = role == AgentRole.RISK_MANAGEMENT && riskVetoReasons.isNotEmpty()
            val stance = if (isRiskVeto) SignalAction.NO_TRADE else parseAction(matched?.optString("stance") ?: rawAction.name)
            val conf = if (isRiskVeto) 95 else (matched?.optInt("confidence", rawConfidence) ?: rawConfidence).coerceIn(10, 98)
            val summary = if (isRiskVeto) {
                "VETO ACTIVE: ${riskVetoReasons.joinToString("; ")}."
            } else {
                matched?.optString("summary")?.takeIf { it.isNotBlank() } ?: role.specialty
            }
            val keyMetric = if (isRiskVeto) {
                "VETO"
            } else {
                matched?.optString("keyMetric")?.takeIf { it.isNotBlank() } ?: "${conf}%"
            }

            AiAgentReport(
                role = role,
                stance = stance,
                confidence = conf,
                summary = summary,
                keyMetric = keyMetric,
                isOnline = !quote.isStale,
                isVetoActive = isRiskVeto
            )
        }

        // Enforce Risk Management Agent veto authority over final signal
        val riskApproved = riskVetoReasons.isEmpty()
        val finalEnforcedAction = if (!riskApproved && (rawAction == SignalAction.BUY || rawAction == SignalAction.SELL)) {
            SignalAction.NO_TRADE
        } else {
            rawAction
        }

        val finalSignal = TradingSignal(
            id = UUID.randomUUID().toString(),
            symbol = quote.spec.symbol,
            category = quote.spec.category,
            timeframe = technical.timeframe,
            action = finalEnforcedAction,
            entryLow = technical.recommendedEntryLow,
            entryHigh = technical.recommendedEntryHigh,
            stopLoss = technical.recommendedStopLoss,
            tp1 = technical.tp1,
            tp2 = technical.tp2,
            tp3 = technical.tp3,
            riskReward = technical.riskRewardRatio,
            confidence = rawConfidence,
            marketDirection = marketDirection,
            technicalExplanation = techExplanation,
            fundamentalNewsImpact = fundamentalImpact,
            invalidationConditions = invalidation,
            createdAtMs = System.currentTimeMillis(),
            isAiVerified = true,
            riskAgentApproved = riskApproved,
            riskAgentNote = if (riskApproved) {
                "Risk Agent Approved (${riskSettings.riskPerTradePct}% risk/trade)"
            } else {
                "Rejected by Risk Agent: ${riskVetoReasons.joinToString("; ")}"
            },
            sourceTag = if (useDirectKey) "11 AI Agents (Gemini Key)" else "11 AI Agents"
        )

        return MultiAgentConsensusOutput(
            reports = parsedReports,
            chiefSummary = chiefSummary,
            signal = finalSignal
        )
    }

    private fun parseAction(raw: String): SignalAction {
        return when (raw.uppercase().replace(" ", "_")) {
            "BUY" -> SignalAction.BUY
            "SELL" -> SignalAction.SELL
            "HOLD" -> SignalAction.HOLD
            else -> SignalAction.NO_TRADE
        }
    }

    companion object {
        internal fun buildDirectGeminiRequestJson(prompt: String, thinkingLevel: String?): String {
            val actionEnum = JSONArray(listOf("BUY", "SELL", "HOLD", "NO_TRADE"))
            val agentProperties = JSONObject()
                .put("agentIndex", JSONObject().put("type", "INTEGER"))
                .put("stance", JSONObject().put("type", "STRING").put("enum", actionEnum))
                .put("confidence", JSONObject().put("type", "INTEGER"))
                .put("summary", JSONObject().put("type", "STRING"))
                .put("keyMetric", JSONObject().put("type", "STRING"))

            val agentItemSchema = JSONObject()
                .put("type", "OBJECT")
                .put("properties", agentProperties)
                .put("required", JSONArray(listOf("agentIndex", "stance", "confidence", "summary", "keyMetric")))

            val consensusProperties = JSONObject()
                .put("finalAction", JSONObject().put("type", "STRING").put("enum", actionEnum))
                .put("finalConfidence", JSONObject().put("type", "INTEGER"))
                .put("marketDirection", JSONObject().put("type", "STRING"))
                .put("technicalExplanation", JSONObject().put("type", "STRING"))
                .put("fundamentalNewsImpact", JSONObject().put("type", "STRING"))
                .put("invalidationConditions", JSONObject().put("type", "STRING"))
                .put("chiefSummary", JSONObject().put("type", "STRING"))
                .put("agents", JSONObject().put("type", "ARRAY").put("items", agentItemSchema))

            val responseSchema = JSONObject()
                .put("type", "OBJECT")
                .put("properties", consensusProperties)
                .put(
                    "required",
                    JSONArray(
                        listOf(
                            "finalAction",
                            "finalConfidence",
                            "marketDirection",
                            "technicalExplanation",
                            "fundamentalNewsImpact",
                            "invalidationConditions",
                            "chiefSummary",
                            "agents"
                        )
                    )
                )

            val genConfig = JSONObject()
                .put("responseMimeType", "application/json")
                .put("responseSchema", responseSchema)
                .put("maxOutputTokens", 8192)
            if (!thinkingLevel.isNullOrBlank()) {
                genConfig.put("thinkingConfig", JSONObject().put("thinkingLevel", thinkingLevel))
            }

            val contents = JSONArray().put(
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", prompt))
                )
            )

            return JSONObject()
                .put("contents", contents)
                .put("generationConfig", genConfig)
                .toString()
        }

        internal fun extractDirectGeminiResponseText(rawBody: String): String {
            val root = JSONObject(rawBody)
            val candidates = root.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val parts = candidates.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                if (part.optBoolean("thought", false)) continue
                sb.append(part.optString("text", ""))
            }
            return sb.toString().trim()
        }
    }
}
