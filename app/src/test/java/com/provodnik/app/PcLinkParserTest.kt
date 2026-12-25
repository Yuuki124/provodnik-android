package com.provodnik.app

import com.provodnik.app.network.PcLinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PcLinkParserTest {

    @Test
    fun parseQr_readsHostPortAndToken() {
        val parsed = PcLinkParser.parseQr("http://192.168.1.5:38473/?token=ABCD2345")
        assertNotNull(parsed)
        assertEquals("http://192.168.1.5:38473/", parsed!!.baseUrl)
        assertEquals("ABCD2345", parsed.token)
    }

    @Test
    fun parseQr_supportsAdditionalQueryParamsAndEncoding() {
        val parsed = PcLinkParser.parseQr("http://10.0.0.7:38473/?foo=1&token=KO%20D123")
        assertNotNull(parsed)
        assertEquals("KO D123", parsed!!.token)
        assertEquals("http://10.0.0.7:38473/", parsed.baseUrl)
    }

    @Test
    fun parseQr_rejectsWrongInput() {
        assertNull(PcLinkParser.parseQr("http://192.168.1.5:38473/"))
        assertNull(PcLinkParser.parseQr("ftp://192.168.1.5/?token=ABC"))
        assertNull(PcLinkParser.parseQr("просто текст"))
        assertNull(PcLinkParser.parseQr(""))
    }

    @Test
    fun normalizeBaseUrl_addsSchemeAndDefaultPort() {
        assertEquals("http://192.168.0.10:38473/", PcLinkParser.normalizeBaseUrl("192.168.0.10"))
        assertEquals("http://192.168.0.10:8080/", PcLinkParser.normalizeBaseUrl("192.168.0.10:8080"))
        assertEquals("http://192.168.0.10:38473/", PcLinkParser.normalizeBaseUrl("http://192.168.0.10:38473/"))
        assertNull(PcLinkParser.normalizeBaseUrl(""))
        assertNull(PcLinkParser.normalizeBaseUrl("ftp://192.168.0.10"))
    }

    @Test
    fun fromManualInput_buildsConnectionFromFields() {
        val parsed = PcLinkParser.fromManualInput("10.0.0.2:38473", "KOD12345")
        assertNotNull(parsed)
        assertEquals("http://10.0.0.2:38473/", parsed!!.baseUrl)
        assertEquals("KOD12345", parsed.token)
    }

    @Test
    fun fromManualInput_acceptsPastedQrLinkWithoutCode() {
        val parsed = PcLinkParser.fromManualInput("http://10.0.0.2:38473/?token=XYZ12345", "")
        assertNotNull(parsed)
        assertEquals("XYZ12345", parsed!!.token)
        assertEquals("http://10.0.0.2:38473/", parsed.baseUrl)
    }

    @Test
    fun fromManualInput_requiresToken() {
        assertNull(PcLinkParser.fromManualInput("10.0.0.2", "   "))
        assertNull(PcLinkParser.fromManualInput("", "ABCD2345"))
    }
}
