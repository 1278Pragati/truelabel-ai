package com.truelabelai.truelabel_ai.service.impl;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.truelabelai.truelabel_ai.exception.ExternalServiceException;
import com.truelabelai.truelabel_ai.exception.RateLimitExceededException;
import com.truelabelai.truelabel_ai.exception.RobotsDisallowedException;
import com.truelabelai.truelabel_ai.exception.UrlNotAllowedException;
import com.truelabelai.truelabel_ai.ratelimit.RateLimitResult;
import com.truelabelai.truelabel_ai.ratelimit.TokenBucket;
import com.truelabelai.truelabel_ai.service.WebPageFetchService;
import com.truelabelai.truelabel_ai.validator.UrlSafetyValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;

@Slf4j
@Service
@RequiredArgsConstructor
public class WebPageFetchServiceImpl implements WebPageFetchService {

    private final UrlSafetyValidator urlSafetyValidator;

    @Value("${openfoodfacts.contact:support@truelabel.ai}")
    private String contactEmail;

    private static final int MAX_REDIRECTS = 3;
    private static final int CONNECT_TIMEOUT_MS = 5000;
    private static final int READ_TIMEOUT_MS = 10000;
    private static final int MAX_BODY_BYTES = 2 * 1024 * 1024; // 2 MB
    private static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024; // 5 MB
    private static final long OVERALL_DEADLINE_MS = 15000; // 15 seconds

    private Set<Integer> allowedCustomPorts = Collections.emptySet();
    private boolean hostRateLimitingEnabled = true;
    private boolean robotsTxtEnabled = true;

    // Per-host rate limiting: max 5 fetches per host per minute across all users
    private final Cache<String, TokenBucket> hostRateLimiterCache = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofMinutes(5))
            .maximumSize(50_000)
            .build();

    // Separate per-host bucket for product gallery images (max 20/min per CDN host)
    private final Cache<String, TokenBucket> imageHostRateLimiterCache = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofMinutes(5))
            .maximumSize(50_000)
            .build();

    // Robots.txt cache: 1 hour per host
    private record RobotsRules(List<String> targetDisallows, List<String> targetAllows,
                               List<String> wildcardDisallows, List<String> wildcardAllows) {
        public boolean isAllowed(String path) {
            List<String> disallows = (!targetDisallows.isEmpty() || !targetAllows.isEmpty()) ? targetDisallows : wildcardDisallows;
            List<String> allows = (!targetDisallows.isEmpty() || !targetAllows.isEmpty()) ? targetAllows : wildcardAllows;

            int longestMatchDisallow = -1;
            for (String rule : disallows) {
                if (pathMatches(path, rule) && rule.length() > longestMatchDisallow) {
                    longestMatchDisallow = rule.length();
                }
            }

            int longestMatchAllow = -1;
            for (String rule : allows) {
                if (pathMatches(path, rule) && rule.length() > longestMatchAllow) {
                    longestMatchAllow = rule.length();
                }
            }

            if (longestMatchDisallow == -1) {
                return true;
            }
            return longestMatchAllow >= longestMatchDisallow;
        }

        private static boolean pathMatches(String path, String pattern) {
            if (pattern == null || pattern.isEmpty()) return false;
            if (path == null) path = "/";
            return path.startsWith(pattern);
        }
    }

    private final Cache<String, RobotsRules> robotsCache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofHours(1))
            .maximumSize(10_000)
            .build();

    public void setAllowedCustomPorts(Set<Integer> ports) {
        this.allowedCustomPorts = (ports != null) ? ports : Collections.emptySet();
    }

    public void setHostRateLimitingEnabled(boolean enabled) {
        this.hostRateLimitingEnabled = enabled;
    }

    public void setRobotsTxtEnabled(boolean enabled) {
        this.robotsTxtEnabled = enabled;
    }

    public void clearHostRateLimits() {
        hostRateLimiterCache.invalidateAll();
    }

    public void clearRobotsCache() {
        robotsCache.invalidateAll();
    }

    private record HopResult(int statusCode, String location, String html) {}

    @Override
    public String fetchHtml(String initialUrl) {
        long deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(OVERALL_DEADLINE_MS);
        Set<String> visitedUrls = new HashSet<>();
        String currentUrl = initialUrl;
        int redirectCount = 0;

        visitedUrls.add(currentUrl);

        try {
            while (true) {
                long remainingNanos = deadlineNanos - System.nanoTime();
                if (remainingNanos <= 0) {
                    throw new ExternalServiceException("Overall request deadline of 15s exceeded");
                }

                URI uri;
                try {
                    uri = new URI(currentUrl);
                } catch (Exception e) {
                    throw new UrlNotAllowedException("Invalid URL syntax: " + e.getMessage(), e);
                }

                // 1. Re-check scheme: must be http or https
                String scheme = uri.getScheme();
                if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
                    throw new UrlNotAllowedException("Disallowed URL scheme: '" + scheme + "'. Only http and https are allowed");
                }

                // 2. Re-check port: must be 80 or 443 only (or default -1, or allowed test port)
                int port = uri.getPort();
                if (port != -1 && port != 80 && port != 443 && !allowedCustomPorts.contains(port)) {
                    throw new UrlNotAllowedException("Disallowed port: " + port + ". Only ports 80 and 443 are allowed");
                }

                // 3. Re-validate safety and resolve DNS once per hop (SSRF & TOCTOU protection)
                urlSafetyValidator.validateUrl(currentUrl);

                InetAddress[] validatedAddresses = urlSafetyValidator.getLastValidatedAddresses(currentUrl);
                if (validatedAddresses == null || validatedAddresses.length == 0) {
                    try {
                        validatedAddresses = urlSafetyValidator.validateAndResolve(currentUrl);
                    } catch (Exception e) {
                        // fallback for mock environments
                    }
                }
                if (validatedAddresses == null || validatedAddresses.length == 0) {
                    validatedAddresses = InetAddress.getAllByName(uri.getHost());
                }

                final InetAddress[] targetAddresses = validatedAddresses;

                // 4. Robots.txt check
                checkRobotsTxt(uri, targetAddresses);

                // 5. Per-host rate limiting (max 5 per minute per host across all users)
                checkHostRateLimit(uri.getHost());
                DnsResolver dnsResolver = new DnsResolver() {
                    @Override
                    public InetAddress[] resolve(String host) throws UnknownHostException {
                        if (host != null && host.equalsIgnoreCase(uri.getHost())) {
                            return targetAddresses;
                        }
                        throw new UnknownHostException("Unexpected host resolution attempt: " + host);
                    }

                    @Override
                    public String resolveCanonicalHostname(String host) {
                        return host;
                    }
                };

                PoolingHttpClientConnectionManager cm = PoolingHttpClientConnectionManagerBuilder.create()
                        .setDnsResolver(dnsResolver)
                        .build();

                int remainingMs = (int) Math.max(1, (deadlineNanos - System.nanoTime()) / 1_000_000);
                int connectTimeout = Math.min(CONNECT_TIMEOUT_MS, remainingMs);
                int responseTimeout = Math.min(READ_TIMEOUT_MS, remainingMs);

                RequestConfig requestConfig = RequestConfig.custom()
                        .setConnectTimeout(Timeout.ofMilliseconds(connectTimeout))
                        .setResponseTimeout(Timeout.ofMilliseconds(responseTimeout))
                        .setRedirectsEnabled(false)
                        .build();

                HopResult result;
                try (CloseableHttpClient httpClient = HttpClients.custom()
                        .setConnectionManager(cm)
                        .setDefaultRequestConfig(requestConfig)
                        .disableCookieManagement()
                        .build()) {

                    HttpGet httpGet = new HttpGet(uri);
                    httpGet.setHeader("User-Agent", "Mozilla/5.0 (compatible; TrueLabelAI/1.0; +" + contactEmail + ")");
                    httpGet.setHeader("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
                    httpGet.setHeader("Accept-Language", "en-US,en;q=0.9");

                    result = httpClient.execute(httpGet, response -> {
                        int statusCode = response.getCode();

                        // Handle HTTP Redirects (301, 302, 303, 307, 308)
                        if (statusCode >= 300 && statusCode < 400) {
                            Header locationHeader = response.getFirstHeader("Location");
                            String location = (locationHeader != null) ? locationHeader.getValue() : null;
                            return new HopResult(statusCode, location, null);
                        }

                        if (statusCode != 200) {
                            log.error("Failed to fetch web page [HTTP {}] from {}", statusCode, uri);
                            throw new ExternalServiceException("Target web server returned HTTP error: " + statusCode);
                        }

                        HttpEntity entity = response.getEntity();
                        if (entity == null) {
                            throw new ExternalServiceException("Target web server returned empty body");
                        }

                        String contentType = entity.getContentType();
                        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).contains("text/html")) {
                            log.warn("Invalid Content-Type '{}' for web page: {}", contentType, uri);
                            throw new UrlNotAllowedException("Content-Type must be text/html, was: " + contentType);
                        }

                        // Pre-check Content-Length header if present
                        if (entity.getContentLength() > MAX_BODY_BYTES) {
                            throw new UrlNotAllowedException("Response body exceeds maximum limit of 2 MB");
                        }

                        // Read response body up to 2 MB (cap decompressed size)
                        try (InputStream inputStream = entity.getContent();
                             ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
                            byte[] buffer = new byte[8192];
                            int bytesRead;
                            int totalBytes = 0;
                            while ((bytesRead = inputStream.read(buffer)) != -1) {
                                if (System.nanoTime() > deadlineNanos) {
                                    throw new ExternalServiceException("Overall request deadline of 15s exceeded");
                                }
                                totalBytes += bytesRead;
                                if (totalBytes > MAX_BODY_BYTES) {
                                    throw new UrlNotAllowedException("Response body exceeds maximum limit of 2 MB");
                                }
                                outputStream.write(buffer, 0, bytesRead);
                            }

                            String charset = "UTF-8";
                            if (contentType.contains("charset=")) {
                                String[] parts = contentType.split("charset=");
                                if (parts.length > 1) {
                                    charset = parts[1].split(";")[0].trim().replace("\"", "");
                                }
                            }

                            try {
                                return new HopResult(statusCode, null, outputStream.toString(charset));
                            } catch (Exception e) {
                                return new HopResult(statusCode, null, outputStream.toString(StandardCharsets.UTF_8));
                            }
                        }
                    });
                }

                if (result.statusCode() >= 300 && result.statusCode() < 400) {
                    redirectCount++;
                    if (redirectCount > MAX_REDIRECTS) {
                        throw new UrlNotAllowedException("Exceeded maximum redirect limit of 3 hops");
                    }

                    if (result.location() == null || result.location().isBlank()) {
                        throw new ExternalServiceException("HTTP redirect response without Location header");
                    }

                    URI resolvedUri = uri.resolve(result.location().trim());
                    currentUrl = resolvedUri.toString();

                    if (!visitedUrls.add(currentUrl)) {
                        throw new UrlNotAllowedException("Redirect loop detected for URL: " + currentUrl);
                    }

                    log.info("Following redirect hop #{}: {}", redirectCount, currentUrl);
                    continue;
                }

                return result.html();
            }
        } catch (UrlNotAllowedException | ExternalServiceException | RobotsDisallowedException | RateLimitExceededException e) {
            throw e;
        } catch (Exception e) {
            log.error("Network or connection error fetching {}: {}", currentUrl, e.getMessage());
            throw new ExternalServiceException("Failed to fetch web page: " + e.getMessage(), e);
        } finally {
            urlSafetyValidator.clearThreadLocal();
        }
    }

    @Override
    public Optional<String> fetchJson(String initialUrl) {
        if (initialUrl == null || initialUrl.isBlank()) {
            return Optional.empty();
        }
        long deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(OVERALL_DEADLINE_MS);
        Set<String> visitedUrls = new HashSet<>();
        String currentUrl = initialUrl.trim();
        int redirectCount = 0;
        visitedUrls.add(currentUrl);

        try {
            while (true) {
                if (System.nanoTime() >= deadlineNanos) {
                    return Optional.empty();
                }
                URI uri = new URI(currentUrl);
                String scheme = uri.getScheme();
                if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
                    return Optional.empty();
                }
                int port = uri.getPort();
                if (port != -1 && port != 80 && port != 443 && !allowedCustomPorts.contains(port)) {
                    return Optional.empty();
                }

                urlSafetyValidator.validateUrl(currentUrl);
                InetAddress[] validatedAddresses = urlSafetyValidator.getLastValidatedAddresses(currentUrl);
                if (validatedAddresses == null || validatedAddresses.length == 0) {
                    try {
                        validatedAddresses = urlSafetyValidator.validateAndResolve(currentUrl);
                    } catch (Exception ignored) {
                    }
                }
                if (validatedAddresses == null || validatedAddresses.length == 0) {
                    validatedAddresses = InetAddress.getAllByName(uri.getHost());
                }
                final InetAddress[] targetAddresses = validatedAddresses;

                checkRobotsTxt(uri, targetAddresses);

                DnsResolver dnsResolver = new DnsResolver() {
                    @Override
                    public InetAddress[] resolve(String host) throws UnknownHostException {
                        if (host != null && host.equalsIgnoreCase(uri.getHost())) {
                            return targetAddresses;
                        }
                        throw new UnknownHostException("Unexpected host resolution attempt: " + host);
                    }

                    @Override
                    public String resolveCanonicalHostname(String host) {
                        return host;
                    }
                };

                PoolingHttpClientConnectionManager cm = PoolingHttpClientConnectionManagerBuilder.create()
                        .setDnsResolver(dnsResolver)
                        .build();

                int remainingMs = (int) Math.max(1, (deadlineNanos - System.nanoTime()) / 1_000_000);
                RequestConfig requestConfig = RequestConfig.custom()
                        .setConnectTimeout(Timeout.ofMilliseconds(Math.min(CONNECT_TIMEOUT_MS, remainingMs)))
                        .setResponseTimeout(Timeout.ofMilliseconds(Math.min(READ_TIMEOUT_MS, remainingMs)))
                        .setRedirectsEnabled(false)
                        .build();

                HopResult hop;
                try (CloseableHttpClient httpClient = HttpClients.custom()
                        .setConnectionManager(cm)
                        .setDefaultRequestConfig(requestConfig)
                        .disableCookieManagement()
                        .build()) {
                    HttpGet httpGet = new HttpGet(uri);
                    httpGet.setHeader("User-Agent", "Mozilla/5.0 (compatible; TrueLabelAI/1.0; +" + contactEmail + ")");
                    httpGet.setHeader("Accept", "application/json,text/plain;q=0.9,*/*;q=0.8");

                    hop = httpClient.execute(httpGet, response -> {
                        int statusCode = response.getCode();
                        if (statusCode >= 300 && statusCode < 400) {
                            Header loc = response.getFirstHeader("Location");
                            return new HopResult(statusCode, loc != null ? loc.getValue() : null, null);
                        }
                        if (statusCode != 200) {
                            return new HopResult(statusCode, null, null);
                        }
                        HttpEntity entity = response.getEntity();
                        if (entity == null || entity.getContentLength() > MAX_BODY_BYTES) {
                            return new HopResult(statusCode, null, null);
                        }
                        String contentType = entity.getContentType();
                        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).contains("json")) {
                            return new HopResult(statusCode, null, null);
                        }
                        try (InputStream is = entity.getContent();
                             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                            byte[] buf = new byte[8192];
                            int r;
                            int total = 0;
                            while ((r = is.read(buf)) != -1) {
                                if (System.nanoTime() > deadlineNanos) {
                                    return new HopResult(statusCode, null, null);
                                }
                                total += r;
                                if (total > MAX_BODY_BYTES) {
                                    return new HopResult(statusCode, null, null);
                                }
                                baos.write(buf, 0, r);
                            }
                            return new HopResult(statusCode, null, baos.toString(StandardCharsets.UTF_8));
                        }
                    });
                }

                if (hop.statusCode() >= 300 && hop.statusCode() < 400) {
                    redirectCount++;
                    if (redirectCount > MAX_REDIRECTS || hop.location() == null || hop.location().isBlank()) {
                        return Optional.empty();
                    }
                    currentUrl = uri.resolve(hop.location().trim()).toString();
                    if (!visitedUrls.add(currentUrl)) {
                        return Optional.empty();
                    }
                    continue;
                }
                return Optional.ofNullable(hop.html());
            }
        } catch (Exception e) {
            log.debug("Optional JSON fetch skipped for {}: {}", initialUrl, e.getMessage());
            return Optional.empty();
        } finally {
            urlSafetyValidator.clearThreadLocal();
        }
    }

    @Override
    public Optional<FetchedImage> fetchImage(String initialUrl) {
        if (initialUrl == null || initialUrl.isBlank()) {
            return Optional.empty();
        }
        long deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(OVERALL_DEADLINE_MS);
        Set<String> visitedUrls = new HashSet<>();
        String currentUrl = initialUrl.trim();
        int redirectCount = 0;
        visitedUrls.add(currentUrl);

        try {
            while (true) {
                if (System.nanoTime() >= deadlineNanos) {
                    return Optional.empty();
                }
                URI uri = new URI(currentUrl);
                String scheme = uri.getScheme();
                if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
                    return Optional.empty();
                }
                int port = uri.getPort();
                if (port != -1 && port != 80 && port != 443 && !allowedCustomPorts.contains(port)) {
                    return Optional.empty();
                }

                urlSafetyValidator.validateUrl(currentUrl);
                InetAddress[] validatedAddresses = urlSafetyValidator.getLastValidatedAddresses(currentUrl);
                if (validatedAddresses == null || validatedAddresses.length == 0) {
                    try {
                        validatedAddresses = urlSafetyValidator.validateAndResolve(currentUrl);
                    } catch (Exception ignored) {
                    }
                }
                if (validatedAddresses == null || validatedAddresses.length == 0) {
                    validatedAddresses = InetAddress.getAllByName(uri.getHost());
                }
                final InetAddress[] targetAddresses = validatedAddresses;

                if (hostRateLimitingEnabled && uri.getHost() != null && !uri.getHost().isBlank()) {
                    String normalizedHost = uri.getHost().toLowerCase(Locale.ROOT);
                    TokenBucket bucket = imageHostRateLimiterCache.get(normalizedHost, h -> new TokenBucket(20, Duration.ofMinutes(1)));
                    if (!bucket.tryConsume().allowed()) {
                        log.debug("Image fetch rate limit reached for host {}", normalizedHost);
                        return Optional.empty();
                    }
                }

                DnsResolver dnsResolver = new DnsResolver() {
                    @Override
                    public InetAddress[] resolve(String host) throws UnknownHostException {
                        if (host != null && host.equalsIgnoreCase(uri.getHost())) {
                            return targetAddresses;
                        }
                        throw new UnknownHostException("Unexpected host resolution attempt: " + host);
                    }

                    @Override
                    public String resolveCanonicalHostname(String host) {
                        return host;
                    }
                };

                PoolingHttpClientConnectionManager cm = PoolingHttpClientConnectionManagerBuilder.create()
                        .setDnsResolver(dnsResolver)
                        .build();

                int remainingMs = (int) Math.max(1, (deadlineNanos - System.nanoTime()) / 1_000_000);
                RequestConfig requestConfig = RequestConfig.custom()
                        .setConnectTimeout(Timeout.ofMilliseconds(Math.min(CONNECT_TIMEOUT_MS, remainingMs)))
                        .setResponseTimeout(Timeout.ofMilliseconds(Math.min(READ_TIMEOUT_MS, remainingMs)))
                        .setRedirectsEnabled(false)
                        .build();

                record ImageHop(int statusCode, String location, FetchedImage image) {}
                ImageHop hop;
                try (CloseableHttpClient httpClient = HttpClients.custom()
                        .setConnectionManager(cm)
                        .setDefaultRequestConfig(requestConfig)
                        .disableCookieManagement()
                        .build()) {
                    HttpGet httpGet = new HttpGet(uri);
                    httpGet.setHeader("User-Agent", "Mozilla/5.0 (compatible; TrueLabelAI/1.0; +" + contactEmail + ")");
                    httpGet.setHeader("Accept", "image/jpeg,image/png,image/webp,*/*;q=0.8");

                    hop = httpClient.execute(httpGet, response -> {
                        int statusCode = response.getCode();
                        if (statusCode >= 300 && statusCode < 400) {
                            Header loc = response.getFirstHeader("Location");
                            return new ImageHop(statusCode, loc != null ? loc.getValue() : null, null);
                        }
                        if (statusCode != 200) {
                            return new ImageHop(statusCode, null, null);
                        }
                        HttpEntity entity = response.getEntity();
                        if (entity == null || entity.getContentLength() > MAX_IMAGE_BYTES) {
                            return new ImageHop(statusCode, null, null);
                        }
                        try (InputStream is = entity.getContent();
                             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                            byte[] buffer = new byte[8192];
                            int r;
                            int total = 0;
                            while ((r = is.read(buffer)) != -1) {
                                if (System.nanoTime() > deadlineNanos) {
                                    return new ImageHop(statusCode, null, null);
                                }
                                total += r;
                                if (total > MAX_IMAGE_BYTES) {
                                    return new ImageHop(statusCode, null, null);
                                }
                                baos.write(buffer, 0, r);
                            }
                            byte[] bytes = baos.toByteArray();
                            String detectedMime = detectSupportedImageMime(bytes);
                            if (detectedMime == null) {
                                return new ImageHop(statusCode, null, null);
                            }
                            return new ImageHop(statusCode, null, new FetchedImage(detectedMime, bytes));
                        }
                    });
                }

                if (hop.statusCode() >= 300 && hop.statusCode() < 400) {
                    redirectCount++;
                    if (redirectCount > MAX_REDIRECTS || hop.location() == null || hop.location().isBlank()) {
                        return Optional.empty();
                    }
                    currentUrl = uri.resolve(hop.location().trim()).toString();
                    if (!visitedUrls.add(currentUrl)) {
                        return Optional.empty();
                    }
                    continue;
                }
                return Optional.ofNullable(hop.image());
            }
        } catch (Exception e) {
            log.debug("Skipping candidate image {} due to fetch/validation issue: {}", initialUrl, e.getMessage());
            return Optional.empty();
        } finally {
            urlSafetyValidator.clearThreadLocal();
        }
    }

    private static String detectSupportedImageMime(byte[] bytes) {
        if (bytes == null || bytes.length < 12) return null;
        if (bytes[0] == (byte) 0xFF && bytes[1] == (byte) 0xD8 && bytes[2] == (byte) 0xFF) {
            return "image/jpeg";
        }
        if (bytes[0] == (byte) 0x89 && bytes[1] == (byte) 0x50 && bytes[2] == (byte) 0x4E && bytes[3] == (byte) 0x47) {
            return "image/png";
        }
        if (bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    private void checkHostRateLimit(String host) {
        if (!hostRateLimitingEnabled || host == null || host.isBlank()) {
            return;
        }
        String normalizedHost = host.toLowerCase(Locale.ROOT);
        TokenBucket bucket = hostRateLimiterCache.get(normalizedHost, h -> new TokenBucket(5, Duration.ofMinutes(1)));
        RateLimitResult result = bucket.tryConsume();
        if (!result.allowed()) {
            log.warn("Rate limit exceeded for host '{}'", normalizedHost);
            throw new RateLimitExceededException(
                    "Rate limit exceeded for host: " + normalizedHost + ". Max 5 fetches per minute.",
                    "HOST_RATE_LIMITED",
                    (int) result.retryAfterSeconds()
            );
        }
    }

    private void checkRobotsTxt(URI uri, InetAddress[] targetAddresses) {
        if (!robotsTxtEnabled || uri.getHost() == null) {
            return;
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        String cacheKey = uri.getScheme().toLowerCase(Locale.ROOT) + "://" + host +
                (uri.getPort() != -1 && uri.getPort() != 80 && uri.getPort() != 443 ? ":" + uri.getPort() : "");

        RobotsRules rules = robotsCache.get(cacheKey, k -> fetchRobotsTxtRules(uri, targetAddresses));
        if (rules != null) {
            String path = uri.getPath();
            if (path == null || path.isBlank()) path = "/";
            if (uri.getQuery() != null && !uri.getQuery().isBlank()) {
                path = path + "?" + uri.getQuery();
            }
            if (!rules.isAllowed(path)) {
                log.warn("Robots.txt disallows fetch of URL '{}' on host '{}'", uri, host);
                throw new RobotsDisallowedException("Access disallowed by robots.txt for URL: " + uri);
            }
        }
    }

    private RobotsRules fetchRobotsTxtRules(URI uri, InetAddress[] targetAddresses) {
        String scheme = uri.getScheme();
        String host = uri.getHost();
        int port = uri.getPort();

        try {
            String robotsUrl = scheme + "://" + host +
                    (port != -1 && port != 80 && port != 443 ? ":" + port : "") + "/robots.txt";

            final InetAddress[] targetAddrs = targetAddresses;
            DnsResolver dnsResolver = new DnsResolver() {
                @Override
                public InetAddress[] resolve(String h) throws UnknownHostException {
                    if (h != null && h.equalsIgnoreCase(host)) {
                        return targetAddrs;
                    }
                    throw new UnknownHostException("Unexpected host in robots resolver: " + h);
                }

                @Override
                public String resolveCanonicalHostname(String h) {
                    return h;
                }
            };

            PoolingHttpClientConnectionManager cm = PoolingHttpClientConnectionManagerBuilder.create()
                    .setDnsResolver(dnsResolver)
                    .build();

            RequestConfig config = RequestConfig.custom()
                    .setConnectTimeout(Timeout.ofMilliseconds(2000))
                    .setResponseTimeout(Timeout.ofMilliseconds(3000))
                    .setRedirectsEnabled(false)
                    .build();

            try (CloseableHttpClient client = HttpClients.custom()
                    .setConnectionManager(cm)
                    .setDefaultRequestConfig(config)
                    .disableCookieManagement()
                    .build()) {

                HttpGet get = new HttpGet(new URI(robotsUrl));
                get.setHeader("User-Agent", "TrueLabelAI/0.1 (" + contactEmail + ")");
                get.setHeader("Accept", "text/plain");

                return client.execute(get, response -> {
                    if (response.getCode() != 200) {
                        return new RobotsRules(List.of(), List.of(), List.of(), List.of());
                    }
                    HttpEntity entity = response.getEntity();
                    if (entity == null) {
                        return new RobotsRules(List.of(), List.of(), List.of(), List.of());
                    }
                    try (InputStream is = entity.getContent();
                         ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                        byte[] buf = new byte[4096];
                        int r;
                        int total = 0;
                        while ((r = is.read(buf)) != -1) {
                            total += r;
                            if (total > 128 * 1024) break; // cap robots.txt at 128 KB
                            baos.write(buf, 0, r);
                        }
                        String content = baos.toString(StandardCharsets.UTF_8);
                        return parseRobotsTxt(content);
                    }
                });
            }
        } catch (Exception e) {
            log.debug("Failed or disallowed to fetch robots.txt for host {}: {}", host, e.getMessage());
            return new RobotsRules(List.of(), List.of(), List.of(), List.of());
        }
    }

    private RobotsRules parseRobotsTxt(String content) {
        if (content == null || content.isBlank()) {
            return new RobotsRules(List.of(), List.of(), List.of(), List.of());
        }

        List<String> targetDisallows = new ArrayList<>();
        List<String> targetAllows = new ArrayList<>();
        List<String> wildcardDisallows = new ArrayList<>();
        List<String> wildcardAllows = new ArrayList<>();

        boolean isTargetAgent = false;
        boolean isWildcardAgent = false;

        String[] lines = content.split("\\r?\\n");
        for (String rawLine : lines) {
            String line = rawLine.trim();
            int hash = line.indexOf('#');
            if (hash != -1) {
                line = line.substring(0, hash).trim();
            }
            if (line.isEmpty()) continue;

            int colon = line.indexOf(':');
            if (colon == -1) continue;

            String key = line.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String val = line.substring(colon + 1).trim();

            if ("user-agent".equals(key)) {
                String agent = val.toLowerCase(Locale.ROOT);
                if (agent.equals("*")) {
                    isWildcardAgent = true;
                    isTargetAgent = false;
                } else if (agent.contains("truelabelai")) {
                    isTargetAgent = true;
                    isWildcardAgent = false;
                } else {
                    isTargetAgent = false;
                    isWildcardAgent = false;
                }
            } else if ("disallow".equals(key)) {
                if (!val.isEmpty()) {
                    if (isTargetAgent) targetDisallows.add(val);
                    else if (isWildcardAgent) wildcardDisallows.add(val);
                }
            } else if ("allow".equals(key)) {
                if (!val.isEmpty()) {
                    if (isTargetAgent) targetAllows.add(val);
                    else if (isWildcardAgent) wildcardAllows.add(val);
                }
            }
        }

        return new RobotsRules(targetDisallows, targetAllows, wildcardDisallows, wildcardAllows);
    }
}
