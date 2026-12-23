package com.truelabelai.truelabel_ai.validator;

import com.truelabelai.truelabel_ai.exception.UrlNotAllowedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.InetAddress;
import java.net.UnknownHostException;

import static org.junit.jupiter.api.Assertions.*;

class UrlSafetyValidatorTest {

    private UrlSafetyValidator validator;

    @BeforeEach
    void setUp() {
        validator = new UrlSafetyValidator();
    }

    @Test
    @DisplayName("Valid public HTTPS URL passes validation (hermetic DNS)")
    void testValidPublicUrl() {
        validator.setDnsResolver(host -> new InetAddress[]{InetAddress.getByName("93.184.216.34")});
        assertDoesNotThrow(() -> validator.validateUrl("https://example.com/product/oats?id=123"));
    }

    @Test
    @Tag("network")
    @DisplayName("Valid public HTTPS URL passes validation with real DNS")
    void testValidPublicUrlRealDns() {
        assertDoesNotThrow(() -> validator.validateUrl("https://example.com/product/oats?id=123"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ftp://example.com/test",
            "file:///etc/passwd",
            "gopher://example.com",
            "javascript:alert(1)",
            "data:text/html,<html></html>",
            "ssh://git@github.com"
    })
    @DisplayName("Non-HTTP/HTTPS schemes are rejected")
    void testDisallowedSchemes(String url) {
        assertThrows(UrlNotAllowedException.class, () -> validator.validateUrl(url));
    }

    @Test
    @DisplayName("Embedded credentials in URL are rejected")
    void testCredentialsRejected() {
        assertThrows(UrlNotAllowedException.class, () -> validator.validateUrl("http://admin:secret@example.com/test"));
        assertThrows(UrlNotAllowedException.class, () -> validator.validateUrl("http://user@example.com/test"));
    }

    @Test
    @DisplayName("URLs exceeding max length 2048 are rejected")
    void testMaxLength() {
        String longUrl = "https://example.com/" + "a".repeat(2040);
        assertThrows(UrlNotAllowedException.class, () -> validator.validateUrl(longUrl));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://127.0.0.1/admin",
            "http://localhost/metrics",
            "http://10.0.0.1/internal",
            "http://10.255.255.255/",
            "http://172.16.0.1/config",
            "http://172.31.255.254/",
            "http://192.168.1.1/router",
            "http://169.254.169.254/latest/meta-data/",
            "http://169.254.1.1/",
            "http://0.0.0.0/",
            "http://224.0.0.1/",
            "http://[::1]/",
            "http://[fc00::1]/",
            "http://[fd12:3456:789a:1::1]/",
            "http://[fe80::1]/",
            "http://[::ffff:127.0.0.1]/",
            "http://[::ffff:169.254.169.254]/"
    })
    @DisplayName("SSRF target IPs (loopback, private, link-local, cloud metadata, multicast, IPv6) are rejected")
    void testSsrfIpTargetsRejected(String url) {
        assertThrows(UrlNotAllowedException.class, () -> validator.validateUrl(url));
    }

    @Test
    @DisplayName("DNS resolution pointing to private IP is detected and rejected")
    void testDnsPointingToPrivateIp() {
        validator.setDnsResolver(host -> {
            if ("innocent-looking-domain.com".equals(host)) {
                return new InetAddress[]{InetAddress.getByName("10.0.0.5")};
            }
            return InetAddress.getAllByName(host);
        });

        assertThrows(UrlNotAllowedException.class,
                () -> validator.validateUrl("https://innocent-looking-domain.com/product"));
    }

    @Test
    @DisplayName("DNS resolution pointing to loopback 127.0.0.1 is rejected")
    void testDnsPointingToLoopback() {
        validator.setDnsResolver(host -> {
            if ("rebinding-domain.com".equals(host)) {
                return new InetAddress[]{InetAddress.getByName("127.0.0.1")};
            }
            return InetAddress.getAllByName(host);
        });

        assertThrows(UrlNotAllowedException.class,
                () -> validator.validateUrl("https://rebinding-domain.com/secret"));
    }

    @Test
    @DisplayName("DNS resolution failure throws UrlNotAllowedException")
    void testDnsResolutionFailure() {
        validator.setDnsResolver(host -> {
            throw new UnknownHostException("Host not found");
        });

        assertThrows(UrlNotAllowedException.class,
                () -> validator.validateUrl("https://nonexistent-host-domain-12345.com/item"));
    }

    @Test
    @DisplayName("normalizeUrl removes tracking parameters, fragments, lowercases host, and sorts query parameters")
    void testNormalizeUrl() {
        String raw = "HTTPS://WWW.Example.COM:443/products/cookies?utm_source=google&b=2&utm_medium=cpc&a=1#ingredients-section";
        String normalized = UrlSafetyValidator.normalizeUrl(raw);

        assertEquals("https://www.example.com/products/cookies?a=1&b=2", normalized);
    }

    @Test
    @DisplayName("normalizeUrl handles clean URLs and default HTTP port")
    void testNormalizeCleanUrl() {
        String raw = "http://example.com:80/item";
        String normalized = UrlSafetyValidator.normalizeUrl(raw);

        assertEquals("http://example.com/item", normalized);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://localhost/admin",
            "http://app.localhost/metrics",
            "http://api.internal/keys",
            "http://db.local/data",
            "http://router.lan/status",
            "http://nas.home.arpa/files"
    })
    @DisplayName("Explicit local, internal, and .local domains are rejected")
    void testLocalAndInternalDomainsRejected(String url) {
        assertThrows(UrlNotAllowedException.class, () -> validator.validateUrl(url));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://2130706433/",
            "http://0x7f000001/",
            "http://017700000001/",
            "http://0177.0.0.1/",
            "http://0x7f.0.0.1/",
            "http://127.1/",
            "http://127.0.1/",
            "http://127.000.000.001/"
    })
    @DisplayName("Numeric-encoded IP addresses in decimal, octal, hex, or shorthand are rejected")
    void testNumericEncodedIpsRejected(String url) {
        assertThrows(UrlNotAllowedException.class, () -> validator.validateUrl(url));
    }

    @Test
    @DisplayName("DNS rebinding TOCTOU: validateAndResolve resolves once and pins the address")
    void testDnsRebindingResolutionPinsFirstAddress() throws Exception {
        java.util.concurrent.atomic.AtomicInteger callCount = new java.util.concurrent.atomic.AtomicInteger(0);
        InetAddress publicIp = InetAddress.getByName("93.184.216.34");
        InetAddress loopbackIp = InetAddress.getByName("127.0.0.1");

        validator.setDnsResolver(host -> {
            if ("rebind.example.com".equals(host)) {
                if (callCount.getAndIncrement() == 0) {
                    return new InetAddress[]{publicIp};
                } else {
                    return new InetAddress[]{loopbackIp};
                }
            }
            return InetAddress.getAllByName(host);
        });

        // First call resolves to public IP and validates successfully
        InetAddress[] addresses = validator.validateAndResolve("http://rebind.example.com/product");
        assertNotNull(addresses);
        assertEquals(1, addresses.length);
        assertEquals("93.184.216.34", addresses[0].getHostAddress());
        assertEquals(1, callCount.get(), "DNS should be resolved exactly once");

        // Stored last validated addresses must be the public IP
        InetAddress[] stored = validator.getLastValidatedAddresses("http://rebind.example.com/product");
        assertNotNull(stored);
        assertEquals("93.184.216.34", stored[0].getHostAddress());
    }

    @Test
    @DisplayName("Fake DNS resolver returning public IP first and 127.0.0.1 second is rejected")
    void testFakeDnsResolverReturningPublicFirstAndLoopbackSecond() throws Exception {
        InetAddress publicIp = InetAddress.getByName("93.184.216.34");
        InetAddress loopbackIp = InetAddress.getByName("127.0.0.1");

        validator.setDnsResolver(host -> {
            if ("dual.example.com".equals(host)) {
                return new InetAddress[]{publicIp, loopbackIp};
            }
            return InetAddress.getAllByName(host);
        });

        assertThrows(UrlNotAllowedException.class,
                () -> validator.validateUrl("https://dual.example.com/product"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://singlelabel/product",
            "http://intranet/index",
            "http://corp/data",
            "http://database/login",
            "http://myrouter/status"
    })
    @DisplayName("Single-label hostnames without dots are rejected")
    void testSingleLabelHostnamesRejected(String url) {
        assertThrows(UrlNotAllowedException.class, () -> validator.validateUrl(url));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://[fe80::1%25eth0]/product",
            "http://[fe80::1%eth0]/product",
            "http://[fe80::1%1]/status"
    })
    @DisplayName("IPv6 zone identifiers are rejected")
    void testIpv6ZoneIdsRejected(String url) {
        assertThrows(UrlNotAllowedException.class, () -> validator.validateUrl(url));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            // Decimal IPv4
            "http://2130706433/",
            // Hex IPv4
            "http://0x7f000001/",
            "http://0x7f.0.0.1/",
            "http://0x7f.1/",
            // Octal IPv4
            "http://017700000001/",
            "http://0177.0.0.1/",
            // Short-form IPv4
            "http://127.1/",
            "http://127.0.1/",
            "http://127.000.000.001/",
            // IPv4-compatible IPv6
            "http://[::127.0.0.1]/",
            "http://[::93.184.216.34]/",
            // IPv4-mapped IPv6
            "http://[::ffff:127.0.0.1]/",
            "http://[::ffff:93.184.216.34]/",
            // NAT64 pointing to private IPv4
            "http://[64:ff9b::127.0.0.1]/",
            "http://[64:ff9b::10.0.0.1]/",
            "http://[64:ff9b::169.254.169.254]/",
            "http://[64:ff9b::192.168.1.1]/",
            // Cloud metadata names
            "http://metadata.google.internal/computeMetadata/v1/",
            "http://metadata/v1/",
            // Internal and local domains
            "http://localhost/test",
            "http://test.localhost/test",
            "http://app.local/test",
            "http://app.internal/test",
            "http://gateway.home.arpa/test"
    })
    @DisplayName("Blocked hostnames and numeric/IPv6 IP encodings are rejected")
    void testBlockedHostnamesAndEncodings(String url) {
        assertThrows(UrlNotAllowedException.class, () -> validator.validateUrl(url));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://example.com:8080/test",
            "https://example.com:8443/test",
            "http://example.com:22/test",
            "http://example.com:3306/test"
    })
    @DisplayName("Non-80/443 ports are rejected")
    void testNonStandardPortsRejected(String url) {
        assertThrows(UrlNotAllowedException.class, () -> validator.validateUrl(url));
    }
}
