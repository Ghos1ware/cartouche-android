package com.limelight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.net.URI;

public class LanPreviewPinTest {
    private static final byte[] CERT = "the PC's certificate".getBytes();
    private static final byte[] OTHER = "someone else's certificate".getBytes();
    private static final String PIN = LanPreviewPin.sha256(CERT);
    private static final URI ADDRESS = LanPreviewPin.address("https://192.168.1.20:47976/?cartouche-share=abc");

    @Test
    public void goodFingerprintOnTheAddressIsAccepted() {
        assertNotNull(ADDRESS);
        assertTrue(LanPreviewPin.accepts(PIN, ADDRESS, "https://192.168.1.20:47976/game.js", CERT));
    }

    @Test
    public void badFingerprintIsRefused() {
        assertFalse(LanPreviewPin.accepts(PIN, ADDRESS, "https://192.168.1.20:47976/", OTHER));
        assertFalse(LanPreviewPin.accepts(PIN, ADDRESS, "https://192.168.1.20:47976/", null));
    }

    @Test
    public void otherHostIsRefusedEvenWithTheRightCertificate() {
        assertFalse(LanPreviewPin.accepts(PIN, ADDRESS, "https://192.168.1.21:47976/", CERT));
        assertFalse(LanPreviewPin.accepts(PIN, ADDRESS, "https://cartouche.gg/", CERT));
    }

    @Test
    public void otherPortIsRefusedEvenWithTheRightCertificate() {
        assertFalse(LanPreviewPin.accepts(PIN, ADDRESS, "https://192.168.1.20:8443/", CERT));
        assertFalse(LanPreviewPin.accepts(PIN, ADDRESS, "https://192.168.1.20/", CERT));
    }

    @Test
    public void nonHttpsFailingUrlIsRefused() {
        assertFalse(LanPreviewPin.accepts(PIN, ADDRESS, "http://192.168.1.20:47976/", CERT));
    }

    @Test
    public void fingerprintFormat() {
        assertEquals(64, PIN.length());
        assertEquals(PIN, LanPreviewPin.fingerprint(PIN.toLowerCase()));
        assertNull(LanPreviewPin.fingerprint(PIN.substring(1)));
        assertNull(LanPreviewPin.fingerprint(PIN.substring(0, 62) + "ZZ"));
        assertNull(LanPreviewPin.fingerprint(null));
    }

    @Test
    public void addressMustBeHttps() {
        assertNull(LanPreviewPin.address("http://192.168.1.20:47976/"));
        assertNull(LanPreviewPin.address("javascript:alert(1)"));
        assertNull(LanPreviewPin.address("https://user@192.168.1.20/"));
    }

    @Test
    public void navigationStaysOnTheAddress() {
        assertTrue(LanPreviewPin.sameOrigin(ADDRESS, "https://192.168.1.20:47976/other"));
        assertFalse(LanPreviewPin.sameOrigin(ADDRESS, "https://192.168.1.20:1/"));
        assertFalse(LanPreviewPin.sameOrigin(ADDRESS, "https://example.com:47976/"));
    }
}
