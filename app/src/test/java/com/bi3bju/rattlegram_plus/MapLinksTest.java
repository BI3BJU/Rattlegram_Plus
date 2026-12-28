package com.bi3bju.rattlegram_plus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MapLinksTest {
    @Test
    public void pinTitleCombinesCallSignAndContactNote() {
        assertEquals("BI3BJU[家]", MapLinks.pinTitle("BI3BJU", "家", "Location"));
    }

    @Test
    public void pinTitleOmitsEmptyNote() {
        assertEquals("BI3BJU", MapLinks.pinTitle("BI3BJU", "", "Location"));
        assertEquals("BI3BJU", MapLinks.pinTitle(" BI3BJU ", "  ", "Location"));
    }

    @Test
    public void pinTitleFallsBackWithoutCallSign() {
        assertEquals("Location", MapLinks.pinTitle("", "", "Location"));
        assertEquals("Location", MapLinks.pinTitle("  ", "家", "Location"));
        assertEquals("Location", MapLinks.pinTitle(null, null, "Location"));
    }

    @Test
    public void geoUriUsesTheFullPinTitle() {
        // Amap shows the q= label verbatim and does not decode %XX escapes.
        assertEquals(
                "geo:39.900000,116.400000?q=39.900000,116.400000(BI3BJU[家])",
                MapLinks.geoUri(39.9, 116.4, "BI3BJU[家]"));
    }

    @Test
    public void geoUriKeepsTheTitleReadableWithoutBreakingTheUri() {
        assertEquals(
                "geo:1.000000,2.000000?q=1.000000,2.000000(A B％C＃D＆E）F＋G)",
                MapLinks.geoUri(1.0, 2.0, "A B%C#D&E)F+G"));
    }

    @Test
    public void bingUrlContainsThePinTitle() {
        String url = MapLinks.bingUrl(39.9, 116.4, "BI3BJU[家]");
        assertTrue(url.startsWith(
                "https://www.bing.com/maps/default.aspx?cp=39.900000~116.400000&lvl=16&style=r&sp=point.39.900000_116.400000_"));
        assertTrue(url.endsWith("BI3BJU%5B%E5%AE%B6%5D"));
    }

    @Test
    public void bingUrlSanitizesPointFieldSeparators() {
        String url = MapLinks.bingUrl(39.9, 116.4, "A_B~C");
        assertTrue(url.endsWith("A%20B%20C"));
    }
}
