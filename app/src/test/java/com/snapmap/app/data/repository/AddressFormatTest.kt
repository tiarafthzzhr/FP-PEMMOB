package com.snapmap.app.data.repository

import android.app.Application
import android.location.Address
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/** Format hasil reverse geocoding: "Nama jalan/tempat, Kecamatan, Kota". */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AddressFormatTest {

    private fun address(block: Address.() -> Unit) = Address(Locale.forLanguageTag("id-ID")).apply(block)

    @Test
    fun streetDistrictCity() {
        val result = LocationRepository.formatAddress(address {
            featureName = "12"           // nomor rumah → diabaikan
            subThoroughfare = "12"
            thoroughfare = "Jalan Pahlawan"
            subLocality = "Bubutan"
            subAdminArea = "Kota Surabaya"
        })
        assertEquals("Jalan Pahlawan, Bubutan, Kota Surabaya", result)
    }

    @Test
    fun placeNameIsKept_andDuplicatesRemoved() {
        val result = LocationRepository.formatAddress(address {
            featureName = "Tugu Pahlawan"
            thoroughfare = "Jalan Pahlawan"
            locality = "Surabaya"
        })
        assertEquals("Tugu Pahlawan, Jalan Pahlawan, Surabaya", result)
    }

    @Test
    fun plusCodeIsDropped() {
        // Hasil Geocoder nyata di kampus ITS (emulator, 2026-12-07)
        val result = LocationRepository.formatAddress(address {
            featureName = "PQCV+GXH"
            subLocality = "Keputih"
            subAdminArea = "Surabaya"
        })
        assertEquals("Keputih, Surabaya", result)
    }

    @Test
    fun plusCodeIsStrippedFromAddressLineFallback() {
        val result = LocationRepository.formatAddress(address {
            featureName = "PQCV+GXH"
            setAddressLine(0, "PQCV+GXH, Keputih, Surabaya")
        })
        assertEquals("Keputih, Surabaya", result)
    }
}
