package com.truelabelai.truelabel_ai.validator;

import com.truelabelai.truelabel_ai.exception.UrlNotAllowedException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.*;
import java.util.*;

@Slf4j
@Component
public class UrlSafetyValidator {

    public static final int MAX_URL_LENGTH = 2048;

    private Set<Integer> allowedCustomPorts = Collections.emptySet();

    @FunctionalInterface
    public interface DnsResolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    private DnsResolver dnsResolver = InetAddress::getAllByName;

    private final ThreadLocal<Map<String, InetAddress[]>> threadResolvedAddresses =
            ThreadLocal.withInitial(HashMap::new);

    public void setDnsResolver(DnsResolver dnsResolver) {
        this.dnsResolver = dnsResolver;
    }

    public DnsResolver getDnsResolver() {
        return this.dnsResolver;
    }

    public void setAllowedCustomPorts(Set<Integer> ports) {
        this.allowedCustomPorts = (ports != null) ? ports : Collections.emptySet();
    }

    public void clearThreadLocal() {
        threadResolvedAddresses.remove();
    }

    /**
     * Retrieves the pre-validated addresses from the most recent validation of rawUrl on this thread.
     */
    public InetAddress[] getLastValidatedAddresses(String rawUrl) {
        return threadResolvedAddresses.get().get(rawUrl);
    }

    /**
     * Validates that the URL satisfies SSRF protection rules:
     * - http or https protocol only
     * - no embedded credentials
     * - max length 2048 characters
     * - host resolves to public, non-disallowed IP addresses
     */
    public void validateUrl(String rawUrl) {
        validateAndResolve(rawUrl);
    }

    /**
     * Validates that the URL satisfies SSRF protection rules and returns the resolved,
     * pre-validated IP addresses.
     */
    public InetAddress[] validateAndResolve(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new UrlNotAllowedException("URL must not be null or blank");
        }

        if (rawUrl.length() > MAX_URL_LENGTH) {
            throw new UrlNotAllowedException("URL length exceeds maximum limit of " + MAX_URL_LENGTH + " characters");
        }

        URI uri;
        try {
            uri = new URI(rawUrl.trim());
        } catch (URISyntaxException e) {
            throw new UrlNotAllowedException("Invalid URL syntax: " + e.getMessage(), e);
        }

        String scheme = uri.getScheme();
        if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
            throw new UrlNotAllowedException("Disallowed URL scheme: '" + scheme + "'. Only http and https are allowed");
        }

        int port = uri.getPort();
        if (port != -1 && port != 80 && port != 443 && !allowedCustomPorts.contains(port)) {
            throw new UrlNotAllowedException("Disallowed port: " + port + ". Only ports 80 and 443 are allowed");
        }

        if (uri.getUserInfo() != null && !uri.getUserInfo().isBlank()) {
            throw new UrlNotAllowedException("URL must not contain embedded user credentials");
        }

        String host = uri.getHost();
        validateHost(host);

        // Check if host is direct IP address or hostname
        InetAddress[] addresses;
        try {
            addresses = dnsResolver.resolve(host);
        } catch (UnknownHostException e) {
            log.warn("DNS resolution failed for host '{}': {}", host, e.getMessage());
            throw new UrlNotAllowedException("Failed to resolve host: " + host, e);
        }

        if (addresses == null || addresses.length == 0) {
            throw new UrlNotAllowedException("Host did not resolve to any IP address: " + host);
        }

        for (InetAddress address : addresses) {
            validateAddress(address);
        }

        threadResolvedAddresses.get().put(rawUrl, addresses);
        return addresses;
    }

    /**
     * Validates that the hostname is not localhost, local, internal, or a numeric-encoded IP.
     */
    public void validateHost(String host) {
        if (host == null || host.isBlank()) {
            throw new UrlNotAllowedException("URL host is missing or invalid");
        }

        String lower = host.toLowerCase(Locale.ROOT);

        // IPv6 zone ID (% or %25) in host
        if (host.contains("%") || lower.contains("%25")) {
            throw new UrlNotAllowedException("IPv6 zone identifier is prohibited: " + host);
        }

        // Bracketed IPv6 literal
        if (host.startsWith("[") && host.endsWith("]")) {
            String ipv6Body = host.substring(1, host.length() - 1);
            if (ipv6Body.contains("%")) {
                throw new UrlNotAllowedException("IPv6 zone identifier is prohibited: " + host);
            }
            String lowerIpv6 = ipv6Body.toLowerCase(Locale.ROOT);
            if (lowerIpv6.startsWith("::ffff:") || lowerIpv6.startsWith("0:0:0:0:0:ffff:") ||
                    (lowerIpv6.startsWith("::") && lowerIpv6.contains("."))) {
                throw new UrlNotAllowedException("IPv4-mapped or IPv4-compatible IPv6 address is prohibited: " + host);
            }
            return;
        }

        // Cloud metadata hostnames
        if (lower.equals("metadata.google.internal") || lower.endsWith(".metadata.google.internal") ||
                lower.equals("metadata") || lower.endsWith(".metadata")) {
            throw new UrlNotAllowedException("Access to cloud metadata host is prohibited: " + host);
        }

        // Local / internal hostnames and reserved TLDs
        if (lower.equals("localhost") || lower.endsWith(".localhost") ||
                lower.equals("internal") || lower.endsWith(".internal") ||
                lower.equals("local") || lower.endsWith(".local") ||
                lower.equals("home.arpa") || lower.endsWith(".home.arpa") ||
                lower.equals("lan") || lower.endsWith(".lan")) {
            throw new UrlNotAllowedException("Access to local/internal host is prohibited: " + host);
        }

        // Numeric-encoded IP addresses (decimal, octal, hex, shorthand dotted forms)
        if (isNumericEncodedIp(host)) {
            throw new UrlNotAllowedException("Access to numeric-encoded IP address is prohibited: " + host);
        }

        // Single-label hostnames
        String hostWithoutTrailingDot = lower.endsWith(".") ? lower.substring(0, lower.length() - 1) : lower;
        if (!hostWithoutTrailingDot.contains(".")) {
            throw new UrlNotAllowedException("Single-label hostname is prohibited: " + host);
        }
    }

    /**
     * Detects numeric-encoded IP addresses (decimal, octal, hex, shorthand dotted forms).
     */
    public static boolean isNumericEncodedIp(String host) {
        if (host == null || host.isBlank()) {
            return false;
        }

        // Bracketed IPv6 literal is checked separately
        if (host.startsWith("[") && host.endsWith("]")) {
            return false;
        }

        // Single integer format (e.g. 2130706433 or 0x7f000001 or 017700000001)
        if (host.matches("^\\d+$") || host.matches("^0[xX][0-9a-fA-F]+$")) {
            return true;
        }

        // Dotted parts
        String[] parts = host.split("\\.", -1);
        if (parts.length >= 1 && parts.length <= 4) {
            boolean allNumeric = true;
            boolean hasEncodedPart = false;
            for (String part : parts) {
                if (part.matches("^0[xX][0-9a-fA-F]+$")) {
                    hasEncodedPart = true;
                } else if (part.matches("^0[0-7]+$") && part.length() > 1) {
                    hasEncodedPart = true;
                } else if (part.matches("^\\d+$")) {
                    if (part.length() > 1 && part.startsWith("0")) {
                        hasEncodedPart = true;
                    }
                } else {
                    allNumeric = false;
                    break;
                }
            }
            if (allNumeric) {
                // If any part had hex/octal or if it has fewer than 4 parts (e.g. 127.1, 127.0.1)
                if (hasEncodedPart || parts.length < 4) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Validates that the resolved IP address is public and safe to contact.
     */
    public void validateAddress(InetAddress address) {
        if (isDisallowedAddress(address)) {
            log.warn("SSRF attempt blocked for address: {}", address.getHostAddress());
            throw new UrlNotAllowedException("Access to target IP address is prohibited: " + address.getHostAddress());
        }
    }

    /**
     * Checks if an IP address belongs to loopback, private, link-local, multicast,
     * cloud metadata, or unroutable ranges.
     */
    public boolean isDisallowedAddress(InetAddress address) {
        if (address == null) {
            return true;
        }

        // Java built-in checks
        if (address.isAnyLocalAddress() ||
                address.isLoopbackAddress() ||
                address.isLinkLocalAddress() ||
                address.isSiteLocalAddress() ||
                address.isMulticastAddress()) {
            return true;
        }

        // IPv6 zone / scope id check
        if (address instanceof Inet6Address ip6) {
            if (ip6.getScopeId() != 0 || ip6.getScopedInterface() != null) {
                return true;
            }
        }

        byte[] bytes = address.getAddress();

        if (bytes.length == 4) {
            // IPv4 Checks
            int b0 = bytes[0] & 0xFF;
            int b1 = bytes[1] & 0xFF;
            int b2 = bytes[2] & 0xFF;
            int b3 = bytes[3] & 0xFF;

            // 0.0.0.0/8 (Current network)
            if (b0 == 0) return true;

            // 10.0.0.0/8 (Private)
            if (b0 == 10) return true;

            // 100.64.0.0/10 (Shared / Carrier Grade NAT)
            if (b0 == 100 && (b1 & 0xC0) == 64) return true;

            // 127.0.0.0/8 (Loopback)
            if (b0 == 127) return true;

            // 169.254.0.0/16 (Link Local, including Cloud Metadata 169.254.169.254)
            if (b0 == 169 && b1 == 254) return true;

            // 172.16.0.0/12 (Private)
            if (b0 == 172 && (b1 >= 16 && b1 <= 31)) return true;

            // 192.0.0.0/24 (IETF Protocol Assignments)
            if (b0 == 192 && b1 == 0 && b2 == 0) return true;

            // 192.0.2.0/24 (TEST-NET-1)
            if (b0 == 192 && b1 == 0 && b2 == 2) return true;

            // 192.168.0.0/16 (Private)
            if (b0 == 192 && b1 == 168) return true;

            // 198.18.0.0/15 (Benchmarking)
            if (b0 == 198 && (b1 & 0xFE) == 18) return true;

            // 198.51.100.0/24 (TEST-NET-2)
            if (b0 == 198 && b1 == 51 && b2 == 100) return true;

            // 203.0.113.0/24 (TEST-NET-3)
            if (b0 == 203 && b1 == 0 && b2 == 113) return true;

            // 224.0.0.0/4 (Multicast)
            if ((b0 & 0xF0) == 224) return true;

            // 240.0.0.0/4 (Reserved)
            if ((b0 & 0xF0) == 240) return true;

            // 255.255.255.255 (Broadcast)
            if (b0 == 255 && b1 == 255 && b2 == 255 && b3 == 255) return true;

            return false;
        } else if (bytes.length == 16) {
            // IPv6 Checks
            int b0 = bytes[0] & 0xFF;
            int b1 = bytes[1] & 0xFF;

            // IPv4-compatible IPv6 (::a.b.c.d), including :: and ::1
            boolean isIpv4Compatible = true;
            for (int i = 0; i < 12; i++) {
                if (bytes[i] != 0) {
                    isIpv4Compatible = false;
                    break;
                }
            }
            if (isIpv4Compatible) {
                return true;
            }

            // IPv4-mapped IPv6 (::ffff:x.x.x.x) - block all
            boolean isIpv4Mapped = true;
            for (int i = 0; i < 10; i++) {
                if (bytes[i] != 0) {
                    isIpv4Mapped = false;
                    break;
                }
            }
            if (isIpv4Mapped && (bytes[10] & 0xFF) == 0xFF && (bytes[11] & 0xFF) == 0xFF) {
                return true;
            }

            // 64:ff9b::/96 (NAT64) pointing to private/disallowed IPv4
            boolean isNat64 = (bytes[0] == 0 && (bytes[1] & 0xFF) == 0x64 &&
                    (bytes[2] & 0xFF) == 0xFF && (bytes[3] & 0xFF) == 0x9B);
            if (isNat64) {
                for (int i = 4; i < 12; i++) {
                    if (bytes[i] != 0) {
                        isNat64 = false;
                        break;
                    }
                }
            }
            if (isNat64) {
                byte[] ipv4Bytes = Arrays.copyOfRange(bytes, 12, 16);
                try {
                    return isDisallowedAddress(InetAddress.getByAddress(ipv4Bytes));
                } catch (UnknownHostException ignored) {
                    return true;
                }
            }

            // 2002::/16 (6to4) pointing to private/disallowed IPv4
            if ((bytes[0] & 0xFF) == 0x20 && (bytes[1] & 0xFF) == 0x02) {
                byte[] ipv4Bytes = Arrays.copyOfRange(bytes, 2, 6);
                try {
                    if (isDisallowedAddress(InetAddress.getByAddress(ipv4Bytes))) {
                        return true;
                    }
                } catch (UnknownHostException ignored) {
                    return true;
                }
            }

            // fc00::/7 (Unique Local Address / ULA)
            if ((b0 & 0xFE) == 0xFC) return true;

            // fe80::/10 (Link-Local Unicast)
            if (b0 == 0xFE && (b1 & 0xC0) == 0x80) return true;

            // ff00::/8 (Multicast)
            if (b0 == 0xFF) return true;

            // 2001:db8::/32 (Documentation)
            if (b0 == 0x20 && b1 == 0x01 && (bytes[2] & 0xFF) == 0x0D && (bytes[3] & 0xFF) == 0xB8) return true;

            return false;
        }

        return true;
    }

    /**
     * Normalizes a URL:
     * - Lowercases scheme and host
     * - Strips fragment
     * - Strips tracking query parameters (utm_*, fbclid, gclid)
     * - Normalizes default ports and empty path
     */
    public static String normalizeUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }

        try {
            URI uri = new URI(rawUrl.trim());
            if (uri.getUserInfo() != null && !uri.getUserInfo().isBlank()) {
                throw new UrlNotAllowedException("URL must not contain embedded user credentials");
            }
            String scheme = (uri.getScheme() != null) ? uri.getScheme().toLowerCase() : null;
            String host = (uri.getHost() != null) ? uri.getHost().toLowerCase() : null;
            int port = uri.getPort();

            if (scheme != null) {
                if ((scheme.equals("http") && port == 80) || (scheme.equals("https") && port == 443)) {
                    port = -1;
                }
            }

            String path = uri.getPath();
            if (path == null || path.isBlank()) {
                path = "/";
            }

            String query = uri.getQuery();
            String normalizedQuery = null;
            if (query != null && !query.isBlank()) {
                List<String> keptParams = new ArrayList<>();
                for (String param : query.split("&")) {
                    String[] kv = param.split("=", 2);
                    String key = kv[0].trim();
                    if (!key.toLowerCase().startsWith("utm_") &&
                            !key.equalsIgnoreCase("fbclid") &&
                            !key.equalsIgnoreCase("gclid")) {
                        keptParams.add(param);
                    }
                }
                if (!keptParams.isEmpty()) {
                    Collections.sort(keptParams);
                    normalizedQuery = String.join("&", keptParams);
                }
            }

            URI normalizedUri = new URI(
                    scheme,
                    null, // strip any user info
                    host,
                    port,
                    path,
                    normalizedQuery,
                    null // strip fragment
            );

            return normalizedUri.toString();
        } catch (Exception e) {
            throw new UrlNotAllowedException("Failed to normalize URL: " + e.getMessage(), e);
        }
    }
}
