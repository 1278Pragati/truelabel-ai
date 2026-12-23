package com.truelabelai.truelabel_ai.service;

import com.sun.net.httpserver.HttpServer;
import com.truelabelai.truelabel_ai.exception.ExternalServiceException;
import com.truelabelai.truelabel_ai.exception.UrlNotAllowedException;
import com.truelabelai.truelabel_ai.service.impl.WebPageFetchServiceImpl;
import com.truelabelai.truelabel_ai.validator.UrlSafetyValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebPageFetchServiceTest {

    @Mock
    private UrlSafetyValidator urlSafetyValidator;

    private WebPageFetchServiceImpl fetchService;
    private HttpServer server;
    private int port;

    @BeforeEach
    void setUp() throws IOException {
        fetchService = new WebPageFetchServiceImpl(urlSafetyValidator);
        ReflectionTestUtils.setField(fetchService, "contactEmail", "test@truelabel.ai");

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        port = server.getAddress().getPort();
        fetchService.setAllowedCustomPorts(java.util.Set.of(port));
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Successfully fetches HTML content when status is 200 and Content-Type is text/html")
    void testSuccessfulHtmlFetch() {
        server.createContext("/product", exchange -> {
            byte[] response = "<html><body><h1>Organic Rolled Oats</h1></body></html>".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response);
            }
        });

        String url = "http://127.0.0.1:" + port + "/product";
        String html = fetchService.fetchHtml(url);

        assertNotNull(html);
        assertTrue(html.contains("Organic Rolled Oats"));
        verify(urlSafetyValidator).validateUrl(url);
    }

    @Test
    @DisplayName("Follows redirects up to 3 hops and re-validates URL on every hop")
    void testFollowRedirectsRevalidatesEveryHop() {
        server.createContext("/hop1", exchange -> {
            exchange.getResponseHeaders().set("Location", "http://127.0.0.1:" + port + "/hop2");
            exchange.sendResponseHeaders(302, -1);
        });

        server.createContext("/hop2", exchange -> {
            exchange.getResponseHeaders().set("Location", "http://127.0.0.1:" + port + "/final");
            exchange.sendResponseHeaders(301, -1);
        });

        server.createContext("/final", exchange -> {
            byte[] response = "<html><body>Final Content</body></html>".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response);
            }
        });

        String initialUrl = "http://127.0.0.1:" + port + "/hop1";
        String html = fetchService.fetchHtml(initialUrl);

        assertEquals("<html><body>Final Content</body></html>", html);
        // Verified 3 hops: initial, hop2, and final
        verify(urlSafetyValidator, times(3)).validateUrl(anyString());
    }

    @Test
    @DisplayName("Redirect pointing to private IP or disallowed target is rejected during hop validation")
    void testRedirectToUnsafeTargetRejected() {
        server.createContext("/redirect-to-metadata", exchange -> {
            exchange.getResponseHeaders().set("Location", "http://169.254.169.254/latest/meta-data");
            exchange.sendResponseHeaders(302, -1);
        });

        String initialUrl = "http://127.0.0.1:" + port + "/redirect-to-metadata";

        doNothing().when(urlSafetyValidator).validateUrl(initialUrl);
        doThrow(new UrlNotAllowedException("Access to target IP address is prohibited"))
                .when(urlSafetyValidator).validateUrl("http://169.254.169.254/latest/meta-data");

        UrlNotAllowedException ex = assertThrows(UrlNotAllowedException.class,
                () -> fetchService.fetchHtml(initialUrl));
        assertEquals("URL_NOT_ALLOWED", ex.getErrorCode());
    }

    @Test
    @DisplayName("Exceeding maximum 3 redirects throws UrlNotAllowedException")
    void testTooManyRedirectsThrows() {
        server.createContext("/loop1", exchange -> {
            exchange.getResponseHeaders().set("Location", "http://127.0.0.1:" + port + "/loop2");
            exchange.sendResponseHeaders(302, -1);
        });
        server.createContext("/loop2", exchange -> {
            exchange.getResponseHeaders().set("Location", "http://127.0.0.1:" + port + "/loop3");
            exchange.sendResponseHeaders(302, -1);
        });
        server.createContext("/loop3", exchange -> {
            exchange.getResponseHeaders().set("Location", "http://127.0.0.1:" + port + "/loop4");
            exchange.sendResponseHeaders(302, -1);
        });
        server.createContext("/loop4", exchange -> {
            exchange.getResponseHeaders().set("Location", "http://127.0.0.1:" + port + "/loop5");
            exchange.sendResponseHeaders(302, -1);
        });

        String initialUrl = "http://127.0.0.1:" + port + "/loop1";
        assertThrows(UrlNotAllowedException.class, () -> fetchService.fetchHtml(initialUrl));
    }

    @Test
    @DisplayName("Non-HTML Content-Type (e.g. application/pdf, image/png) is rejected with UrlNotAllowedException")
    void testNonHtmlContentTypeRejected() {
        server.createContext("/file.pdf", exchange -> {
            byte[] response = "%PDF-1.5".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/pdf");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response);
            }
        });

        String url = "http://127.0.0.1:" + port + "/file.pdf";
        assertThrows(UrlNotAllowedException.class, () -> fetchService.fetchHtml(url));
    }

    @Test
    @DisplayName("HTTP 500 error on target server throws ExternalServiceException (mapped to 502)")
    void testHttp500ThrowsExternalServiceException() {
        server.createContext("/server-error", exchange -> {
            exchange.sendResponseHeaders(500, -1);
        });

        String url = "http://127.0.0.1:" + port + "/server-error";
        assertThrows(ExternalServiceException.class, () -> fetchService.fetchHtml(url));
    }

    @Test
    @DisplayName("SSRF DNS-rebinding TOCTOU: fetchHtml resolves DNS once and connects using validated address")
    void testDnsRebindingToctouPrevention() {
        java.util.concurrent.atomic.AtomicInteger callCount = new java.util.concurrent.atomic.AtomicInteger(0);

        server.createContext("/rebind-product", exchange -> {
            byte[] response = "<html><body>Safe Content</body></html>".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response);
            }
        });

        UrlSafetyValidator testValidator = new UrlSafetyValidator() {
            @Override
            public void validateAddress(InetAddress address) {
                if ("169.254.169.254".equals(address.getHostAddress())) {
                    throw new UrlNotAllowedException("Access to target IP address is prohibited");
                }
            }
        };

        testValidator.setDnsResolver(host -> {
            if ("rebind.example.com".equals(host)) {
                int count = callCount.getAndIncrement();
                if (count == 0) {
                    return new InetAddress[]{InetAddress.getByName("127.0.0.1")};
                } else {
                    return new InetAddress[]{InetAddress.getByName("169.254.169.254")};
                }
            }
            return InetAddress.getAllByName(host);
        });

        testValidator.setAllowedCustomPorts(java.util.Set.of(port));

        WebPageFetchServiceImpl service = new WebPageFetchServiceImpl(testValidator);
        ReflectionTestUtils.setField(service, "contactEmail", "test@truelabel.ai");
        service.setAllowedCustomPorts(java.util.Set.of(port));

        String html = service.fetchHtml("http://rebind.example.com:" + port + "/rebind-product");
        assertEquals("<html><body>Safe Content</body></html>", html);
        assertEquals(1, callCount.get(), "DNS resolver must be invoked exactly once per hop, preventing TOCTOU rebinding");
    }

    @Test
    @DisplayName("Fake DNS resolver returning public IP first and 127.0.0.1 second is rejected")
    void testFakeDnsResolverReturningPublicAndPrivateThrows() {
        UrlSafetyValidator realValidator = new UrlSafetyValidator();
        realValidator.setDnsResolver(host -> {
            if ("dual.example.com".equals(host)) {
                return new InetAddress[]{
                        InetAddress.getByName("93.184.216.34"),
                        InetAddress.getByName("127.0.0.1")
                };
            }
            return InetAddress.getAllByName(host);
        });

        WebPageFetchServiceImpl service = new WebPageFetchServiceImpl(realValidator);
        assertThrows(UrlNotAllowedException.class,
                () -> service.fetchHtml("http://dual.example.com/product"));
    }

    @Test
    @DisplayName("Redirect to private IP address is rejected during hop validation")
    void testRedirectToPrivateIpRejected() {
        server.createContext("/redirect-to-private", exchange -> {
            exchange.getResponseHeaders().set("Location", "http://10.0.0.1/admin");
            exchange.sendResponseHeaders(302, -1);
        });

        String initialUrl = "http://127.0.0.1:" + port + "/redirect-to-private";

        doNothing().when(urlSafetyValidator).validateUrl(initialUrl);
        doThrow(new UrlNotAllowedException("Access to target IP address is prohibited: 10.0.0.1"))
                .when(urlSafetyValidator).validateUrl("http://10.0.0.1/admin");

        UrlNotAllowedException ex = assertThrows(UrlNotAllowedException.class,
                () -> fetchService.fetchHtml(initialUrl));
        assertTrue(ex.getMessage().contains("prohibited"));
    }

    @Test
    @DisplayName("Immediate redirect loop to the same URL is rejected with UrlNotAllowedException")
    void testRedirectLoopImmediateRejected() {
        server.createContext("/loop-self", exchange -> {
            exchange.getResponseHeaders().set("Location", "http://127.0.0.1:" + port + "/loop-self");
            exchange.sendResponseHeaders(302, -1);
        });

        String initialUrl = "http://127.0.0.1:" + port + "/loop-self";
        UrlNotAllowedException ex = assertThrows(UrlNotAllowedException.class,
                () -> fetchService.fetchHtml(initialUrl));
        assertTrue(ex.getMessage().contains("Redirect loop detected"));
    }

    @Test
    @DisplayName("Response body exceeding 2MB is rejected with UrlNotAllowedException")
    void testOversizedBodyRejected() {
        server.createContext("/oversized", exchange -> {
            byte[] chunk = "A".repeat(64 * 1024).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html");
            exchange.sendResponseHeaders(200, 0); // chunked
            try (OutputStream os = exchange.getResponseBody()) {
                // write 35 chunks = 2.24 MB (> 2MB)
                for (int i = 0; i < 35; i++) {
                    os.write(chunk);
                    os.flush();
                }
            }
        });

        String url = "http://127.0.0.1:" + port + "/oversized";
        UrlNotAllowedException ex = assertThrows(UrlNotAllowedException.class,
                () -> fetchService.fetchHtml(url));
        assertTrue(ex.getMessage().contains("exceeds maximum limit"));
    }

    @Test
    @DisplayName("Gzip bomb with decompressed size exceeding 2MB is capped and rejected")
    void testGzipBombRejected() {
        server.createContext("/gzip-bomb", exchange -> {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (java.util.zip.GZIPOutputStream gzos = new java.util.zip.GZIPOutputStream(baos)) {
                byte[] zeros = new byte[64 * 1024];
                for (int i = 0; i < 48; i++) { // 48 * 64KB = 3 MB decompressed
                    gzos.write(zeros);
                }
            }
            byte[] compressed = baos.toByteArray();

            exchange.getResponseHeaders().set("Content-Type", "text/html");
            exchange.getResponseHeaders().set("Content-Encoding", "gzip");
            exchange.sendResponseHeaders(200, compressed.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(compressed);
            }
        });

        String url = "http://127.0.0.1:" + port + "/gzip-bomb";
        UrlNotAllowedException ex = assertThrows(UrlNotAllowedException.class,
                () -> fetchService.fetchHtml(url));
        assertTrue(ex.getMessage().contains("exceeds maximum limit"));
    }

    @Test
    @DisplayName("Host rate limiter allows 5 fetches per host per minute and blocks the 6th fetch")
    void testHostRateLimiterBlocksSixthFetch() {
        server.createContext("/rate-limited-endpoint", exchange -> {
            byte[] response = "<html><body>Rate Limit Test</body></html>".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response);
            }
        });

        fetchService.clearHostRateLimits();
        String url = "http://127.0.0.1:" + port + "/rate-limited-endpoint";

        // First 5 requests must succeed
        for (int i = 0; i < 5; i++) {
            assertNotNull(fetchService.fetchHtml(url));
        }

        // 6th request must throw RateLimitExceededException
        com.truelabelai.truelabel_ai.exception.RateLimitExceededException ex =
                assertThrows(com.truelabelai.truelabel_ai.exception.RateLimitExceededException.class,
                        () -> fetchService.fetchHtml(url));
        assertEquals("HOST_RATE_LIMITED", ex.getErrorCode());
    }

    @Test
    @DisplayName("Robots.txt disallow for TrueLabelAI blocks fetch with RobotsDisallowedException")
    void testRobotsTxtDisallowRejected() {
        server.createContext("/robots.txt", exchange -> {
            String robotsContent = "User-agent: TrueLabelAI\nDisallow: /disallowed-product\n";
            byte[] bytes = robotsContent.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/plain");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        server.createContext("/disallowed-product", exchange -> {
            byte[] response = "<html><body>Disallowed</body></html>".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response);
            }
        });

        fetchService.clearRobotsCache();
        String url = "http://127.0.0.1:" + port + "/disallowed-product";

        com.truelabelai.truelabel_ai.exception.RobotsDisallowedException ex =
                assertThrows(com.truelabelai.truelabel_ai.exception.RobotsDisallowedException.class,
                        () -> fetchService.fetchHtml(url));
        assertEquals("ROBOTS_DISALLOWED", ex.getErrorCode());
    }

    @Test
    @DisplayName("Non-standard port without explicit allowance is rejected with UrlNotAllowedException")
    void testNonStandardPortRejected() {
        UrlSafetyValidator realValidator = new UrlSafetyValidator();
        WebPageFetchServiceImpl service = new WebPageFetchServiceImpl(realValidator);
        assertThrows(UrlNotAllowedException.class,
                () -> service.fetchHtml("http://example.com:8080/product"));
    }
}
