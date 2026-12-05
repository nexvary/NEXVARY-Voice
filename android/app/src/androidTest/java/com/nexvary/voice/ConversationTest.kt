package com.nexvary.voice

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import java.net.InetAddress
import java.util.concurrent.TimeUnit

class ConversationTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun showsOriginalAndTranslationThenReportsUnavailableModelAfterSwap() {
        MockWebServer().use { server ->
            server.start(InetAddress.getByName("127.0.0.1"), 0)
            rule.runOnIdle {
                val activity = rule.activity
                activity.getSharedPreferences("interface_language", Context.MODE_PRIVATE)
                    .edit().remove("language").apply()
                activity.getSharedPreferences("voice_config", Context.MODE_PRIVATE)
                    .edit().putString("endpoint", "http://127.0.0.1:${server.port}").apply()
            }
            rule.activityRule.scenario.recreate()
            try {
                server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody(
                    JSONObject().put("original_text", "النص الأصلي من المحرك")
                        .put("translated_text", "الترجمة التجريبية")
                        .put("source_language", "hi").put("target_language", "ar").toString()
                ))
                rule.onNodeWithText("المحادثة").performClick()
                rule.onNodeWithText("كلام المتحدث").performScrollTo().performTextInput("नमस्ते")
                rule.onNodeWithText("ترجم وانطق").performScrollTo().performClick()
                waitForText("الترجمة التجريبية")
                rule.onNodeWithText("النص الأصلي من المحرك").performScrollTo().assertIsDisplayed()
                assertTurn(server, "hi", "ar", "नमस्ते")

                server.enqueue(MockResponse().setResponseCode(503))
                rule.onNodeWithContentDescription("تبديل اللغتين").performScrollTo().performClick()
                rule.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("مرحبا")
                rule.onNodeWithText("ترجم وانطق").performScrollTo().performClick()
                val error = "المحرك أو نموذج اللغة غير متاح. تحقق من تثبيت النماذج وتشغيل المحرك."
                waitForText(error)
                rule.onNodeWithText(error).performScrollTo().assertIsDisplayed()
                rule.onNodeWithText("الترجمة التجريبية").assertDoesNotExist()
                assertTurn(server, "ar", "hi", "مرحبا")
            } finally {
                rule.runOnIdle {
                    rule.activity.getSharedPreferences("voice_config", Context.MODE_PRIVATE)
                        .edit().remove("endpoint").apply()
                }
            }
        }
    }

    private fun waitForText(text: String) {
        rule.waitUntil(timeoutMillis = 10_000) {
            rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun assertTurn(server: MockWebServer, source: String, target: String, text: String) {
        val request = server.takeRequest(5, TimeUnit.SECONDS)
        assertNotNull(request)
        requireNotNull(request)
        assertEquals("/v1/translate", request.path)
        val body = JSONObject(request.body.readUtf8())
        assertEquals(text, body.getString("text"))
        assertEquals(source, body.getString("source_language"))
        assertEquals(target, body.getString("target_language"))
    }
}
