package com.nexvary.voice

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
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
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun showsOriginalAndTranslationThenReportsUnavailableModelAfterSwap() {
        withEngine { server, activity ->
            server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody(
                JSONObject().put("original_text", "النص الأصلي من المحرك")
                    .put("translated_text", "الترجمة التجريبية")
                    .put("source_language", "hi").put("target_language", "ar").toString()
            ))
            rule.onNodeWithText("المحادثة").performClick()
            rule.onNode(hasSetTextAction()).performScrollTo().performTextInput("नमस्ते")
            activity.recreate()
            rule.onNode(hasSetTextAction()).assertTextContains("नमस्ते")
            assertEquals(0, server.requestCount)
            rule.onNodeWithText("ترجم وانطق").performScrollTo().performClick()
            assertTurn(server, "hi", "ar", "नमस्ते")
            waitForText("الترجمة التجريبية")
            rule.onNodeWithText("النص الأصلي من المحرك").performScrollTo().assertIsDisplayed()

            server.enqueue(MockResponse().setResponseCode(503))
            rule.onNodeWithContentDescription("تبديل اللغتين").performScrollTo().performClick()
            rule.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("مرحبا")
            rule.onNodeWithText("ترجم وانطق").performScrollTo().performClick()
            assertTurn(server, "ar", "hi", "مرحبا")
            val error = "المحرك أو نموذج اللغة غير متاح. تحقق من تثبيت النماذج وتشغيل المحرك."
            waitForText(error)
            rule.onNodeWithText(error).performScrollTo().assertIsDisplayed()
            rule.onNodeWithText("الترجمة التجريبية").assertDoesNotExist()
        }
    }

    @Test fun editingCredentialsClearsVerifiedConnectionAndRequiresANewProbe() {
        withEngine { server, _ ->
            rule.onNodeWithText("الإعدادات").performClick()
            val tokenField = rule.onNode(hasSetTextAction() and hasText("API Token — لا يتم حفظه"))
            val testConnection = rule.onNodeWithText("اختبار اتصال الخادم")
            tokenField.performScrollTo().performTextInput("fixture-first-token")
            server.enqueue(MockResponse().setBody("""{"status":"ok"}"""))
            server.enqueue(MockResponse().setBody("""{"languages":{"ar":"Arabic","en":"English"}}"""))
            testConnection.performScrollTo().performClick()
            assertProbe(server, "fixture-first-token")
            waitForText("● متصل")

            tokenField.performScrollTo().performTextReplacement("fixture-replacement-token")
            rule.onNodeWithText("● متصل").assertDoesNotExist()
            rule.onNodeWithText("الخادم متصل؛ تحقق من تثبيت نماذج الترجمة.").assertDoesNotExist()
            rule.onNodeWithText("◌ غير مختبر").assertExists()

            server.enqueue(MockResponse().setBody("""{"status":"ok"}"""))
            server.enqueue(MockResponse().setResponseCode(401))
            testConnection.performScrollTo().performClick()
            assertProbe(server, "fixture-replacement-token")
            waitForText("رفض الخادم المصادقة. تحقق من مفتاح الخادم أو أعد مسح QR.")
            rule.onNodeWithText("● غير متصل").assertExists()
        }
    }

    private fun assertProbe(server: MockWebServer, token: String) {
        assertEquals("/health", server.takeRequest(5, TimeUnit.SECONDS)?.path)
        val protectedRequest = server.takeRequest(5, TimeUnit.SECONDS)
        assertEquals("/v1/languages", protectedRequest?.path)
        assertEquals("Bearer $token", protectedRequest?.getHeader("Authorization"))
    }

    private fun withEngine(test: (MockWebServer, ActivityScenario<MainActivity>) -> Unit) {
        MockWebServer().use { server ->
            server.start(InetAddress.getByName("127.0.0.1"), 0)
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val languages = context.getSharedPreferences("interface_language", Context.MODE_PRIVATE)
            val configuration = context.getSharedPreferences("voice_config", Context.MODE_PRIVATE)
            val oldLanguage = languages.getString("language", null)
            val oldEndpoint = configuration.getString("endpoint", null)
            languages.edit().putString("language", "ar").commit()
            configuration.edit().putString("endpoint", "http://127.0.0.1:${server.port}").commit()
            try {
                ActivityScenario.launch(MainActivity::class.java).use { activity ->
                    test(server, activity)
                }
            } finally {
                languages.edit().putString("language", oldLanguage).commit()
                configuration.edit().putString("endpoint", oldEndpoint).commit()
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
        assertNotNull("The app did not reach the test translation server", request)
        requireNotNull(request)
        assertEquals("/v1/translate", request.path)
        val body = JSONObject(request.body.readUtf8())
        assertEquals(text, body.getString("text"))
        assertEquals(source, body.getString("source_language"))
        assertEquals(target, body.getString("target_language"))
    }
}
