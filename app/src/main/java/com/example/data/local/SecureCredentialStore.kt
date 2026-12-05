package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.model.ApiConnectionConfig
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecureCredentialStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        keyStore.getKey(KEY_ALIAS, null)?.let { return it as SecretKey }

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + encrypted.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (_: Exception) {
            ""
        }
    }

    private fun decrypt(cipherText: String): String {
        if (cipherText.isEmpty()) return ""
        return try {
            val combined = Base64.decode(cipherText, Base64.NO_WRAP)
            val ivLen = combined[0].toInt() and 0xFF
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val encrypted = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    fun saveConfig(config: ApiConnectionConfig) {
        prefs.edit()
            .putString(K_BINANCE_KEY, encrypt(config.binanceApiKey))
            .putString(K_BINANCE_SECRET, encrypt(config.binanceApiSecret))
            .putBoolean(K_BINANCE_NO_WITHDRAW, config.binanceWithdrawalsDisabledConfirmed)
            .putString(K_MT5_URL, config.mt5BridgeUrl.trim())
            .putString(K_MT5_LOGIN, config.mt5AccountLogin.trim())
            .putString(K_MT5_TOKEN, encrypt(config.mt5BridgeToken))
            .putString(K_STOCK_PROVIDER, config.stockBrokerProvider)
            .putString(K_STOCK_KEY, encrypt(config.stockApiKey))
            .putString(K_STOCK_SECRET, encrypt(config.stockApiSecret))
            .putBoolean(K_TRADINGVIEW, config.tradingViewWidgetEnabled)
            .putString(K_GEMINI_KEY, encrypt(config.geminiApiKey.trim()))
            .apply()
    }

    fun loadConfig(): ApiConnectionConfig {
        return ApiConnectionConfig(
            binanceApiKey = decrypt(prefs.getString(K_BINANCE_KEY, "").orEmpty()),
            binanceApiSecret = decrypt(prefs.getString(K_BINANCE_SECRET, "").orEmpty()),
            binanceWithdrawalsDisabledConfirmed = prefs.getBoolean(K_BINANCE_NO_WITHDRAW, true),
            mt5BridgeUrl = prefs.getString(K_MT5_URL, "").orEmpty(),
            mt5AccountLogin = prefs.getString(K_MT5_LOGIN, "").orEmpty(),
            mt5BridgeToken = decrypt(prefs.getString(K_MT5_TOKEN, "").orEmpty()),
            stockBrokerProvider = prefs.getString(K_STOCK_PROVIDER, "Alpaca / Polygon").orEmpty(),
            stockApiKey = decrypt(prefs.getString(K_STOCK_KEY, "").orEmpty()),
            stockApiSecret = decrypt(prefs.getString(K_STOCK_SECRET, "").orEmpty()),
            tradingViewWidgetEnabled = prefs.getBoolean(K_TRADINGVIEW, true),
            geminiApiKey = decrypt(prefs.getString(K_GEMINI_KEY, "").orEmpty())
        )
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "trading_command_api_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFS_NAME = "secure_trading_api_store"

        private const val K_BINANCE_KEY = "binance_key"
        private const val K_BINANCE_SECRET = "binance_secret"
        private const val K_BINANCE_NO_WITHDRAW = "binance_no_withdraw"
        private const val K_MT5_URL = "mt5_url"
        private const val K_MT5_LOGIN = "mt5_login"
        private const val K_MT5_TOKEN = "mt5_token"
        private const val K_STOCK_PROVIDER = "stock_provider"
        private const val K_STOCK_KEY = "stock_key"
        private const val K_STOCK_SECRET = "stock_secret"
        private const val K_TRADINGVIEW = "tv_enabled"
        private const val K_GEMINI_KEY = "gemini_api_key"
    }
}
