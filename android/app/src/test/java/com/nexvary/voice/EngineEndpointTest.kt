package com.nexvary.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineEndpointTest {
    @Test fun allowsHttpsAndOnlyLocalHttpInDebug() {
        assertEquals("https://voice.example/api", EngineEndpoint.normalize(" https://voice.example/api/ ", false))
        assertEquals("http://10.0.2.2:8000", EngineEndpoint.normalize("http://10.0.2.2:8000", true))
        assertThrows(IllegalArgumentException::class.java) {
            EngineEndpoint.normalize("http://10.0.2.2:8000", false)
        }
        assertThrows(IllegalArgumentException::class.java) {
            EngineEndpoint.normalize("http://192.168.1.10:8000", true)
        }
    }

    @Test fun rejectsEndpointComponentsThatDoNotBelongInServerSettings() {
        for (endpoint in listOf("https://voice.example?setting=value", "https://voice.example#settings",
            "https://user@voice.example", "https://voice.example:65536", "https://")) {
            assertThrows(IllegalArgumentException::class.java) {
                EngineEndpoint.normalize(endpoint, false)
            }
        }
    }

    @Test fun pairingIsExpiredAtItsDeadline() {
        val session = ComputerPairing.Session("https://192.168.1.12:8000", "", "", 2000)
        assertFalse(session.isExpired(1999))
        assertTrue(session.isExpired(2000))
    }
}
