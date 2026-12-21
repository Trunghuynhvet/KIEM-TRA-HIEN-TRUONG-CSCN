package com.example

import com.example.domain.geo.GoogleMapsUrlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GoogleMapsUrlParserTest {

    @Test
    fun `extracts explicit 3d 4d pin coordinates ignoring viewport center`() {
        val url = "https://www.google.com/maps/place/Test/@10.7700,106.6900,17z/data=!3m1!4b1!4m6!3m5!1s0x0:0x0!8m2!3d10.776912!4d106.700987"
        val res = GoogleMapsUrlParser.parse(url)
        assertTrue(res is GoogleMapsUrlParser.ParseResult.PinPoint)
        val pin = res as GoogleMapsUrlParser.ParseResult.PinPoint
        assertEquals(10.776912, pin.point.lat, 1e-6)
        assertEquals(106.700987, pin.point.lng, 1e-6)
    }

    @Test
    fun `extracts q parameter pin coordinates`() {
        val res = GoogleMapsUrlParser.parse("https://maps.google.com/?q=10.7851,106.7112")
        assertTrue(res is GoogleMapsUrlParser.ParseResult.PinPoint)
        val pin = res as GoogleMapsUrlParser.ParseResult.PinPoint
        assertEquals(10.7851, pin.point.lat, 1e-6)
        assertEquals(106.7112, pin.point.lng, 1e-6)
    }

    @Test
    fun `viewport only link is NOT accepted as facility pin`() {
        val res = GoogleMapsUrlParser.parse("https://www.google.com/maps/@10.7769,106.7009,15z")
        assertTrue(res is GoogleMapsUrlParser.ParseResult.ViewportCenterOnly)
    }

    @Test
    fun `short link without coordinates prompts manual copy without network request`() {
        val res = GoogleMapsUrlParser.parse("https://maps.app.goo.gl/AbCdEf12345")
        assertTrue(res is GoogleMapsUrlParser.ParseResult.ShortLinkUnresolved)
    }

    @Test
    fun `reversed lat lng order and unsupported host are rejected`() {
        val reversed = GoogleMapsUrlParser.parse("https://maps.google.com/?q=106.7009,10.7769")
        assertTrue(reversed is GoogleMapsUrlParser.ParseResult.Invalid)
        assertTrue((reversed as GoogleMapsUrlParser.ParseResult.Invalid).reasonVi.contains("đảo"))

        val badHost = GoogleMapsUrlParser.parse("https://evil.example.com/?q=10.77,106.70")
        assertTrue(badHost is GoogleMapsUrlParser.ParseResult.Invalid)
    }
}
