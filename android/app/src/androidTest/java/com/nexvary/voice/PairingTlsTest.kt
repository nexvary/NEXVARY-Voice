package com.nexvary.voice

import androidx.test.platform.app.InstrumentationRegistry
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.net.InetAddress
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

class PairingTlsTest {
    @Test fun trustsOnlyTheScannedFingerprintAndRestoresTheSession() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val address = "127.0.0.1"
        val certificate = HeldCertificate.Builder().addSubjectAlternativeName(address).build()
        val fingerprint = MessageDigest.getInstance("SHA-256").digest(certificate.certificate.encoded)
            .joinToString("") { "%02x".format(it) }
        val tls = HandshakeCertificates.Builder().heldCertificate(certificate).build()
        val token = "t".repeat(43)

        MockWebServer().use { server ->
            server.useHttps(tls.sslSocketFactory(), false)
            server.start(InetAddress.getByName(address), 0)
            val payload = PairingPayload("https://$address:${server.port}", fingerprint, "c".repeat(43))
            try {
                assertThrows(SSLException::class.java) {
                    ComputerPairing.pair(context, payload.copy(fingerprint = "0".repeat(64)))
                }
                assertNull(server.takeRequest(100, TimeUnit.MILLISECONDS))
                server.enqueue(MockResponse().setBody("""{"token":"$token","expires_in":28800}"""))
                val session = ComputerPairing.pair(context, payload)
                assertEquals("/pair", server.takeRequest(5, TimeUnit.SECONDS)?.path)
                assertEquals(session, ComputerPairing.restore(context))

                server.enqueue(MockResponse().setBody("""{"status":"ok"}"""))
                server.enqueue(MockResponse().setResponseCode(401))
                assertThrows(IllegalStateException::class.java) {
                    TranslationClient.health(session.endpoint, session.token)
                }
                assertEquals("/health", server.takeRequest(5, TimeUnit.SECONDS)?.path)
                val protectedRequest = server.takeRequest(5, TimeUnit.SECONDS)
                assertEquals("/v1/languages", protectedRequest?.path)
                assertEquals("Bearer $token", protectedRequest?.getHeader("Authorization"))

                ComputerPairing.forget(context)
                assertNull(ComputerPairing.active)
                assertNull(ComputerPairing.restore(context))
            } finally {
                ComputerPairing.forget(context)
            }
        }
    }
}
