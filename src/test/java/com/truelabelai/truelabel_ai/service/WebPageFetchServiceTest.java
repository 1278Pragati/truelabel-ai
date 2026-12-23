package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.exception.ExternalServiceException;
import com.truelabelai.truelabel_ai.exception.RateLimitExceededException;
import com.truelabelai.truelabel_ai.exception.RobotsDisallowedException;
import com.truelabelai.truelabel_ai.exception.UrlNotAllowedException;
import com.truelabelai.truelabel_ai.service.impl.WebPageFetchServiceImpl;
import com.truelabelai.truelabel_ai.validator.UrlSafetyValidator;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.HttpClientResponseHandler;
import org.apache.hc.core5.http.io.entity.BasicHttpEntity;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.http.message.BasicClassicHttpResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebPageFetchServiceTest {

    @Mock
    private UrlSafetyValidator urlSafetyValidator;

    private WebPageFetchServiceImpl fetchService;
    private Map<String, Supplier<ClassicHttpResponse>> routes;
    private AtomicReference<DnsResolver> lastCapturedDnsResolver;

    @BeforeEach
    void setUp() throws Exception {
        routes = new ConcurrentHashMap<>();
        lastCapturedDnsResolver = new AtomicReference<>();

        lenient().when(urlSafetyValidator.getLastValidatedAddresses(anyString()))
                .thenReturn(new InetAddress[]{InetAddress.getByName("93.184.216.34")});

        fetchService = new WebPageFetchServiceImpl(urlSafetyValidator);
        ReflectionTestUtils.setField(fetchService, "contactEmail", "test@truelabel.ai");
        fetchService.setHttpClientFactory(createMockHttpClientFactory());
    }

    private WebPageFetchServiceImpl.HttpClientFactory createMockHttpClientFactory() {
        return (dnsResolver, requestConfig) -> {
            lastCapturedDnsResolver.set(dnsResolver);
            CloseableHttpClient client = mock(CloseableHttpClient.class);
            try {
                when(client.execute(any(ClassicHttpRequest.class), any(HttpClientResponseHandler.class)))
                        .thenAnswer(invocation -> {
                            ClassicHttpRequest request = invocation.getArgument(0);
                            HttpClientResponseHandler<?> handler = invocation.getArgument(1);
                            URI uri = request.getUri();
                            Supplier<ClassicHttpResponse> route = routes.get(uri.toString());
                            if (route == null) {
                                route = routes.get(uri.getRawPath());
                            }
                            if (route == null) {
                                return handler.handleResponse(new BasicClassicHttpResponse(404));
                            }
                            try (ClassicHttpResponse response = route.get()) {
                                return handler.handleResponse(response);
                            }
                        });
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            return client;
        };
    }

    private ClassicHttpResponse htmlResponse(int status, String body) {
        BasicClassicHttpResponse response = new BasicClassicHttpResponse(status);
        response.setEntity(new ByteArrayEntity(
                body.getBytes(StandardCharsets.UTF_8),
                ContentType.create("text/html", StandardCharsets.UTF_8)
        ));
        return response;
    }

    private ClassicHttpResponse redirectResponse(int status, String location) {
        BasicClassicHttpResponse response = new BasicClassicHttpResponse(status);
        response.setHeader("Location", location);
        return response;
    }

    @Test
    @DisplayName("Successfully fetches HTML content when status is 200 and Content-Type is text/html")
    void testSuccessfulHtmlFetch() {
        String url = "https://example.com/product";
        routes.put(url, () -> htmlResponse(200, "<html><body><h1>Organic Rolled Oats</h1></body></html>"));

        String html = fetchService.fetchHtml(url);

        assertNotNull(html);
        assertTrue(html.contains("Organic Rolled Oats"));
        verify(urlSafetyValidator).validateUrl(url);
    }

    @Test
    @DisplayName("Follows redirects up to 3 hops and re-validates URL on every hop")
    void testFollowRedirectsRevalidatesEveryHop() {
        routes.put("https://example.com/hop1", () -> redirectResponse(302, "https://example.com/hop2"));
        routes.put("https://example.com/hop2", () -> redirectResponse(301, "https://example.com/final"));
        routes.put("https://example.com/final", () -> htmlResponse(200, "<html><body>Final Content</body></html>"));

        String html = fetchService.fetchHtml("https://example.com/hop1");

        assertEquals("<html><body>Final Content</body></html>", html);
        verify(urlSafetyValidator, times(3)).validateUrl(anyString());
    }

    @Test
    @DisplayName("Redirect pointing to private IP or disallowed target is rejected during hop validation")
    void testRedirectToUnsafeTargetRejected() {
        String initialUrl = "https://example.com/redirect-to-metadata";
        routes.put(initialUrl, () -> redirectResponse(302, "http://169.254.169.254/latest/meta-data"));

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
        routes.put("https://example.com/loop1", () -> redirectResponse(302, "https://example.com/loop2"));
        routes.put("https://example.com/loop2", () -> redirectResponse(302, "https://example.com/loop3"));
        routes.put("https://example.com/loop3", () -> redirectResponse(302, "https://example.com/loop4"));
        routes.put("https://example.com/loop4", () -> redirectResponse(302, "https://example.com/loop5"));

        assertThrows(UrlNotAllowedException.class, () -> fetchService.fetchHtml("https://example.com/loop1"));
    }

    @Test
    @DisplayName("Non-HTML Content-Type (e.g. application/pdf, image/png) is rejected with UrlNotAllowedException")
    void testNonHtmlContentTypeRejected() {
        String url = "https://example.com/file.pdf";
        routes.put(url, () -> {
            BasicClassicHttpResponse response = new BasicClassicHttpResponse(200);
            response.setEntity(new ByteArrayEntity(
                    "%PDF-1.5".getBytes(StandardCharsets.UTF_8),
                    ContentType.APPLICATION_PDF
            ));
            return response;
        });

        assertThrows(UrlNotAllowedException.class, () -> fetchService.fetchHtml(url));
    }

    @Test
    @DisplayName("HTTP 500 error on target server throws ExternalServiceException (mapped to 502)")
    void testHttp500ThrowsExternalServiceException() {
        String url = "https://example.com/server-error";
        routes.put(url, () -> new BasicClassicHttpResponse(500));

        assertThrows(ExternalServiceException.class, () -> fetchService.fetchHtml(url));
    }

    @Test
    @DisplayName("SSRF DNS-rebinding TOCTOU: fetchHtml resolves DNS once and pins validated address")
    void testDnsRebindingToctouPrevention() throws Exception {
        AtomicInteger callCount = new AtomicInteger(0);
        routes.put("https://rebind.example.com/rebind-product",
                () -> htmlResponse(200, "<html><body>Safe Content</body></html>"));

        UrlSafetyValidator testValidator = new UrlSafetyValidator();
        InetAddress publicIp = InetAddress.getByName("93.184.216.34");
        InetAddress metadataIp = InetAddress.getByName("169.254.169.254");
        testValidator.setDnsResolver(host -> {
            if ("rebind.example.com".equals(host)) {
                int count = callCount.getAndIncrement();
                return new InetAddress[]{count == 0 ? publicIp : metadataIp};
            }
            return new InetAddress[]{publicIp};
        });

        WebPageFetchServiceImpl service = new WebPageFetchServiceImpl(testValidator);
        ReflectionTestUtils.setField(service, "contactEmail", "test@truelabel.ai");
        service.setHttpClientFactory(createMockHttpClientFactory());

        String html = service.fetchHtml("https://rebind.example.com/rebind-product");
        assertEquals("<html><body>Safe Content</body></html>", html);
        assertEquals(1, callCount.get(), "DNS resolver must be invoked exactly once per hop, preventing TOCTOU rebinding");
        assertNotNull(lastCapturedDnsResolver.get());
        InetAddress[] pinned = lastCapturedDnsResolver.get().resolve("rebind.example.com");
        assertEquals(1, pinned.length);
        assertEquals("93.184.216.34", pinned[0].getHostAddress());
    }

    @Test
    @DisplayName("Fake DNS resolver returning public IP first and 127.0.0.1 second is rejected")
    void testFakeDnsResolverReturningPublicAndPrivateThrows() throws Exception {
        UrlSafetyValidator realValidator = new UrlSafetyValidator();
        InetAddress publicIp = InetAddress.getByName("93.184.216.34");
        InetAddress loopbackIp = InetAddress.getByName("127.0.0.1");
        realValidator.setDnsResolver(host -> {
            if ("dual.example.com".equals(host)) {
                return new InetAddress[]{publicIp, loopbackIp};
            }
            return new InetAddress[]{publicIp};
        });

        WebPageFetchServiceImpl service = new WebPageFetchServiceImpl(realValidator);
        service.setHttpClientFactory(createMockHttpClientFactory());
        assertThrows(UrlNotAllowedException.class,
                () -> service.fetchHtml("https://dual.example.com/product"));
    }

    @Test
    @DisplayName("Redirect to private IP address is rejected during hop validation")
    void testRedirectToPrivateIpRejected() {
        String initialUrl = "https://example.com/redirect-to-private";
        routes.put(initialUrl, () -> redirectResponse(302, "http://10.0.0.1/admin"));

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
        String initialUrl = "https://example.com/loop-self";
        routes.put(initialUrl, () -> redirectResponse(302, initialUrl));

        UrlNotAllowedException ex = assertThrows(UrlNotAllowedException.class,
                () -> fetchService.fetchHtml(initialUrl));
        assertTrue(ex.getMessage().contains("Redirect loop detected"));
    }

    @Test
    @DisplayName("Response body exceeding 2MB is rejected with UrlNotAllowedException")
    void testOversizedBodyRejected() {
        String url = "https://example.com/oversized";
        byte[] oversized = "A".repeat(2 * 1024 * 1024 + 64 * 1024).getBytes(StandardCharsets.UTF_8);
        routes.put(url, () -> {
            BasicClassicHttpResponse response = new BasicClassicHttpResponse(200);
            response.setEntity(new BasicHttpEntity(
                    new ByteArrayInputStream(oversized),
                    -1, // simulate chunked transfer without Content-Length
                    ContentType.TEXT_HTML
            ));
            return response;
        });

        UrlNotAllowedException ex = assertThrows(UrlNotAllowedException.class,
                () -> fetchService.fetchHtml(url));
        assertTrue(ex.getMessage().contains("exceeds maximum limit"));
    }

    @Test
    @DisplayName("Gzip bomb with decompressed size exceeding 2MB is capped and rejected")
    void testGzipBombRejected() throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (GZIPOutputStream gzos = new GZIPOutputStream(baos)) {
            byte[] zeros = new byte[64 * 1024];
            for (int i = 0; i < 48; i++) { // 48 * 64KB = 3 MB decompressed
                gzos.write(zeros);
            }
        }
        byte[] compressed = baos.toByteArray();

        String url = "https://example.com/gzip-bomb";
        routes.put(url, () -> {
            BasicClassicHttpResponse response = new BasicClassicHttpResponse(200);
            response.setHeader("Content-Encoding", "gzip");
            try {
                response.setEntity(new BasicHttpEntity(
                        new GZIPInputStream(new ByteArrayInputStream(compressed)),
                        -1,
                        ContentType.TEXT_HTML
                ));
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            return response;
        });

        UrlNotAllowedException ex = assertThrows(UrlNotAllowedException.class,
                () -> fetchService.fetchHtml(url));
        assertTrue(ex.getMessage().contains("exceeds maximum limit"));
    }

    @Test
    @DisplayName("Host rate limiter allows 5 fetches per host per minute and blocks the 6th fetch")
    void testHostRateLimiterBlocksSixthFetch() {
        String url = "https://example.com/rate-limited-endpoint";
        routes.put(url, () -> htmlResponse(200, "<html><body>Rate Limit Test</body></html>"));

        fetchService.clearHostRateLimits();

        for (int i = 0; i < 5; i++) {
            assertNotNull(fetchService.fetchHtml(url));
        }

        RateLimitExceededException ex = assertThrows(RateLimitExceededException.class,
                () -> fetchService.fetchHtml(url));
        assertEquals("HOST_RATE_LIMITED", ex.getErrorCode());
    }

    @Test
    @DisplayName("Robots.txt disallow for TrueLabelAI blocks fetch with RobotsDisallowedException")
    void testRobotsTxtDisallowRejected() {
        routes.put("https://example.com/robots.txt", () -> {
            BasicClassicHttpResponse response = new BasicClassicHttpResponse(200);
            response.setEntity(new ByteArrayEntity(
                    "User-agent: TrueLabelAI\nDisallow: /disallowed-product\n".getBytes(StandardCharsets.UTF_8),
                    ContentType.TEXT_PLAIN
            ));
            return response;
        });
        routes.put("https://example.com/disallowed-product",
                () -> htmlResponse(200, "<html><body>Disallowed</body></html>"));

        fetchService.clearRobotsCache();

        RobotsDisallowedException ex = assertThrows(RobotsDisallowedException.class,
                () -> fetchService.fetchHtml("https://example.com/disallowed-product"));
        assertEquals("ROBOTS_DISALLOWED", ex.getErrorCode());
    }

    @Test
    @DisplayName("Non-standard port without explicit allowance is rejected with UrlNotAllowedException")
    void testNonStandardPortRejected() {
        UrlSafetyValidator realValidator = new UrlSafetyValidator();
        WebPageFetchServiceImpl service = new WebPageFetchServiceImpl(realValidator);
        service.setHttpClientFactory(createMockHttpClientFactory());
        assertThrows(UrlNotAllowedException.class,
                () -> service.fetchHtml("http://example.com:8080/product"));
    }
}
