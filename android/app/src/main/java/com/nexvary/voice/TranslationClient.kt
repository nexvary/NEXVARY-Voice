package com.nexvary.voice

import org.json.JSONObject

data class VoiceResult(
    val originalText: String,
    val translatedText: String,
    val source: String,
    val target: String,
)

enum class EngineConnection {
    VERIFIED, GATEWAY_CONFIGURED, UNAVAILABLE,
}

object TranslationClient {
    private fun request(endpoint: String, path: String, token: String, payload: JSONObject?): JSONObject {
        val base = EngineEndpoint.normalize(endpoint)
        val connection = ComputerPairing.connection(base + path)
        try {
            connection.requestMethod = if (payload == null) "GET" else "POST"
            connection.connectTimeout = 8000
            connection.readTimeout = 45000
            connection.setRequestProperty("Accept", "application/json")
            if (token.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer " + token.trim())
            if (payload != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            check(code in 200..299) {
                when (code) {
                    401, 403 -> "رفض الخادم المصادقة. تحقق من مفتاح الخادم أو أعد مسح QR."
                    422 -> "لم يقبل الخادم النص أو اللغات المختارة."
                    503 -> "المحرك أو نموذج اللغة غير متاح. تحقق من تثبيت النماذج وتشغيل المحرك."
                    else -> "تعذر إتمام طلب الترجمة (HTTP $code)."
                }
            }
            return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally { connection.disconnect() }
    }

    fun health(endpoint: String, token: String): EngineConnection {
        val health = request(endpoint, "/health", token, null)
        if (health.optString("status") != "ok") return EngineConnection.UNAVAILABLE
        if (health.optString("service") == "voice-gateway") {
            val capabilities = request(endpoint, "/v1/capabilities", token, null)
            return if (capabilities.optBoolean("worker_configured")) EngineConnection.GATEWAY_CONFIGURED
            else EngineConnection.UNAVAILABLE
        }
        // Engine health is public. Probe an authenticated route before reporting a working connection.
        return if (request(endpoint, "/v1/languages", token, null).has("languages")) EngineConnection.VERIFIED
        else EngineConnection.UNAVAILABLE
    }

    fun translate(endpoint: String, token: String, text: String, direction: Direction): VoiceResult {
        require(direction.isValid()) { "اختر لغتين مختلفتين." }
        require(text.codePointCount(0, text.length) <= 4000) { "الحد الأقصى للنص 4000 حرف." }
        val response = request(endpoint, "/v1/translate", token, JSONObject()
            .put("text", text).put("source_language", direction.source)
            .put("target_language", direction.target))
        return VoiceResult(response.getString("original_text"), response.getString("translated_text"),
            response.getString("source_language"), response.getString("target_language"))
    }

    fun translateSrt(endpoint: String, token: String, content: String, direction: Direction): String {
        require(direction.isValid()) { "اختر لغتين مختلفتين." }
        require(content.isNotBlank() && content.length <= 500_000) { "ملف SRT فارغ أو أكبر من الحد المسموح." }
        return request(endpoint, "/v1/subtitles/translate", token, JSONObject()
            .put("srt", content).put("source_language", direction.source)
            .put("target_language", direction.target)).getString("srt")
    }
}
