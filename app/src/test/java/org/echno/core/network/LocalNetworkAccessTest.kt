package org.echno.core.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNetworkAccessTest {
    @Test
    fun `the emulator's alias and a computer on the Wi-Fi are on the local network`() {
        assertTrue(isOnLocalNetwork("http://10.0.2.2:8080/"))
        assertTrue(isOnLocalNetwork("http://192.168.1.20:8180/realms/echno-realm"))
    }

    @Test
    fun `the device itself and a deployed server are not`() {
        assertFalse(isOnLocalNetwork("http://localhost:8080/"))
        assertFalse(isOnLocalNetwork("http://127.0.0.1:8080/"))
        assertFalse(isOnLocalNetwork("https://backend.echno.in/"))
    }
}
