package com.limelight;

import java.net.URI;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * The rule that pins the PC's preview certificate (the PC's self-signed certificate on the Wi-Fi, whose SHA-256
 * fingerprint reaches the app through the account). Pure Java, so a unit test covers it.
 *
 * A certificate error is waved through only when the certificate's SHA-256 is the fingerprint received AND the
 * failing request is on the address's own host and port. The host name is not what is checked on the certificate
 * (an IP address has none): the fingerprint is. Anything else is refused.
 */
final class LanPreviewPin {
    private LanPreviewPin() {
    }

    /** The preview address: https only, with a host. Null when it is anything else. */
    static URI address(String url) {
        try {
            URI uri = new URI(url);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
                return null;
            }
            return uri;
        } catch (Exception e) {
            return null;
        }
    }

    /** 64 hexadecimal characters (any case, no colons) → 64 upper-case ones; null for anything else. */
    static String fingerprint(String text) {
        if (text == null) {
            return null;
        }
        String hex = text.trim();
        if (!hex.matches("[0-9A-Fa-f]{64}")) {
            return null;
        }
        return hex.toUpperCase(Locale.ROOT);
    }

    static String sha256(byte[] der) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(der);
            StringBuilder out = new StringBuilder(64);
            for (byte b : hash) {
                out.append(String.format("%02X", b & 0xFF));
            }
            return out.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private static int portOf(URI uri) {
        return uri.getPort() != -1 ? uri.getPort() : 443;
    }

    /**
     * @param pinned      the fingerprint received (already normalized)
     * @param address     the preview's address
     * @param failingUrl  the request the error is about
     * @param certificate the DER of the certificate the server presented
     */
    static boolean accepts(String pinned, URI address, String failingUrl, byte[] certificate) {
        if (pinned == null || address == null || failingUrl == null || certificate == null) {
            return false;
        }
        URI failing = address(failingUrl);
        if (failing == null) {
            return false;
        }
        if (!address.getHost().equalsIgnoreCase(failing.getHost()) || portOf(address) != portOf(failing)) {
            return false;
        }
        String presented = sha256(certificate);
        return presented != null && MessageDigest.isEqual(
                presented.getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                pinned.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    }

    /** The page may only load from the address's own host and port. */
    static boolean sameOrigin(URI address, String url) {
        URI other = address(url);
        return other != null && address != null && address.getHost().equalsIgnoreCase(other.getHost()) && portOf(address) == portOf(other);
    }
}
