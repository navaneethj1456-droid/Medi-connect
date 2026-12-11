package com.medpulse.app

import com.medpulse.app.data.maps.CarePlaceType
import com.medpulse.app.data.maps.NearbyCareRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyCareRepositoryTest {

    @Test
    fun parseOverpassResponse_parsesPharmaciesAndHospitalsSortedByDistance() {
        val sampleJson = """
            {
              "elements": [
                {
                  "type": "way",
                  "id": 201,
                  "center": { "lat": 12.9850, "lon": 77.6050 },
                  "tags": {
                    "amenity": "hospital",
                    "name": "City Care Hospital",
                    "addr:street": "MG Road",
                    "phone": "+918012345678"
                  }
                },
                {
                  "type": "node",
                  "id": 101,
                  "lat": 12.9725,
                  "lon": 77.5955,
                  "tags": {
                    "amenity": "pharmacy",
                    "name": "Apollo Medicals",
                    "addr:street": "Brigade Road",
                    "opening_hours": "24/7"
                  }
                }
              ]
            }
        """.trimIndent()

        val places = NearbyCareRepository.parseOverpassResponse(
            rawJson = sampleJson,
            originLat = 12.9716,
            originLon = 77.5946
        )

        assertEquals(2, places.size)
        // Closer node (Apollo Medicals) should come first
        assertEquals("Apollo Medicals", places[0].name)
        assertEquals(CarePlaceType.MEDICAL_SHOP, places[0].type)
        assertEquals("24/7", places[0].openingHours)

        assertEquals("City Care Hospital", places[1].name)
        assertEquals(CarePlaceType.HOSPITAL, places[1].type)
        assertEquals("+918012345678", places[1].phone)
        assertTrue(places[0].distanceKm < places[1].distanceKm)
    }

    @Test
    fun parseNominatimSearchPlaces_parsesFallbackPharmacyResults() {
        val nominatimJson = """
            [
              {
                "place_id": 991,
                "lat": "12.9750",
                "lon": "77.5990",
                "name": "MedPlus Pharmacy",
                "display_name": "MedPlus Pharmacy, Residency Road, Bengaluru"
              }
            ]
        """.trimIndent()

        val places = NearbyCareRepository.parseNominatimSearchPlaces(
            rawJson = nominatimJson,
            type = CarePlaceType.MEDICAL_SHOP,
            originLat = 12.9716,
            originLon = 77.5946
        )
        assertEquals(1, places.size)
        assertEquals("MedPlus Pharmacy", places[0].name)
        assertEquals(CarePlaceType.MEDICAL_SHOP, places[0].type)
    }

    @Test
    fun parsePhotonResponse_parsesGeoJsonPharmaciesAndHospitals() {
        val photonJson = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "properties": {
                    "osm_type": "N",
                    "osm_id": 11677179263,
                    "osm_key": "amenity",
                    "osm_value": "pharmacy",
                    "name": "Amogh Medical",
                    "street": "Subedar Chatram Road",
                    "district": "Gandhinagar",
                    "city": "Bengaluru"
                  },
                  "geometry": {
                    "type": "Point",
                    "coordinates": [77.5770, 12.9780]
                  }
                }
              ]
            }
        """.trimIndent()

        val places = NearbyCareRepository.parsePhotonResponse(
            rawJson = photonJson,
            fallbackType = CarePlaceType.MEDICAL_SHOP,
            originLat = 12.9716,
            originLon = 77.5946
        )
        assertEquals(1, places.size)
        assertEquals("Amogh Medical", places[0].name)
        assertEquals(CarePlaceType.MEDICAL_SHOP, places[0].type)
        assertTrue(places[0].address.contains("Subedar Chatram Road"))
        assertTrue(places[0].distanceKm > 0.5)
    }
}
