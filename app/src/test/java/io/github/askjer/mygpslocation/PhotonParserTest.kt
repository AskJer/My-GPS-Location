package io.github.askjer.mygpslocation

import io.github.askjer.mygpslocation.network.PhotonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotonParserTest {

    @Test
    fun `parses photon search feature collection and converts lng lat order`() {
        val sampleJson = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "geometry": {
                    "type": "Point",
                    "coordinates": [2.294481, 48.858370]
                  },
                  "properties": {
                    "name": "Eiffel Tower",
                    "street": "Avenue Anatole France",
                    "housenumber": "5",
                    "city": "Paris",
                    "postcode": "75007",
                    "country": "France"
                  }
                },
                {
                  "type": "Feature",
                  "geometry": {
                    "type": "Point",
                    "coordinates": [-122.4194, 37.7749]
                  },
                  "properties": {
                    "housenumber": "1",
                    "street": "Dr Carlton B Goodlett Place",
                    "city": "San Francisco",
                    "state": "California",
                    "country": "United States"
                  }
                }
              ]
            }
        """.trimIndent()

        val results = PhotonParser.parseFeatureCollection(sampleJson)
        assertEquals(2, results.size)

        val eiffel = results[0]
        assertEquals("Eiffel Tower", eiffel.displayName)
        assertEquals("5 Avenue Anatole France, Paris, 75007, France", eiffel.subtitle)
        assertEquals(48.858370, eiffel.point.latitude, 1e-6)
        assertEquals(2.294481, eiffel.point.longitude, 1e-6)

        val sf = results[1]
        assertEquals("1 Dr Carlton B Goodlett Place", sf.displayName)
        assertEquals("San Francisco, California, United States", sf.subtitle)
    }

    @Test
    fun `skips invalid coordinates and deduplicates repeated results`() {
        val json = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "geometry": { "type": "Point", "coordinates": [200.0, 95.0] },
                  "properties": { "name": "Invalid" }
                },
                {
                  "type": "Feature",
                  "geometry": { "type": "Point", "coordinates": [-0.1276, 51.5072] },
                  "properties": { "name": "London", "city": "London", "country": "United Kingdom" }
                },
                {
                  "type": "Feature",
                  "geometry": { "type": "Point", "coordinates": [-0.1277, 51.5073] },
                  "properties": { "name": "London", "city": "London", "country": "United Kingdom" }
                }
              ]
            }
        """.trimIndent()

        val results = PhotonParser.parseFeatureCollection(json)
        assertEquals(1, results.size)
        assertEquals("London", results[0].displayName)
        assertEquals("United Kingdom", results[0].subtitle)
    }

    @Test
    fun `handles empty response safely`() {
        assertTrue(PhotonParser.parseFeatureCollection("").isEmpty())
        assertTrue(PhotonParser.parseFeatureCollection("""{"features":[]}""").isEmpty())
    }
}
