package io.github.askjer.mygpslocation

import io.github.askjer.mygpslocation.model.MapStyleOption
import io.github.askjer.mygpslocation.model.MockConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MockConfigTest {

    @Test
    fun `validates photon urls safely`() {
        assertTrue(MockConfig.isValidPhotonUrl("https://photon.komoot.io"))
        assertTrue(MockConfig.isValidPhotonUrl("https://maps.example.org/photon/"))
        assertTrue(MockConfig.isValidPhotonUrl("http://localhost:2322"))
        assertTrue(MockConfig.isValidPhotonUrl("http://127.0.0.1:2322"))

        assertFalse(MockConfig.isValidPhotonUrl(""))
        assertFalse(MockConfig.isValidPhotonUrl("http://insecure.example.com"))
        assertFalse(MockConfig.isValidPhotonUrl("ftp://photon.komoot.io"))
        assertFalse(MockConfig.isValidPhotonUrl("https://bad host.com"))
    }

    @Test
    fun `normalizes photon url and falls back to default when invalid`() {
        val custom = MockConfig(photonBaseUrl = "  https://photon.example.org/  ")
        assertEquals("https://photon.example.org", custom.normalizedPhotonBaseUrl())

        val invalid = MockConfig(photonBaseUrl = "not-a-url")
        assertEquals(MockConfig.DEFAULT_PHOTON_BASE_URL, invalid.normalizedPhotonBaseUrl())
    }

    @Test
    fun `resolves map style option with fallback`() {
        assertEquals(MapStyleOption.BRIGHT, MapStyleOption.fromId("bright"))
        assertEquals(MapStyleOption.POSITRON, MapStyleOption.fromId("positron"))
        assertEquals(MapStyleOption.LIBERTY, MapStyleOption.fromId("unknown"))
        assertEquals(MapStyleOption.LIBERTY, MapStyleOption.fromId(null))
    }
}
