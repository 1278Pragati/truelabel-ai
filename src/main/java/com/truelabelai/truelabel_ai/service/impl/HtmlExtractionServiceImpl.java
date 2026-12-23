package com.truelabelai.truelabel_ai.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.truelabelai.truelabel_ai.exception.InsufficientLabelDataException;
import com.truelabelai.truelabel_ai.service.HtmlExtractionService;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.util.*;

@Slf4j
@Service
public class HtmlExtractionServiceImpl implements HtmlExtractionService {

    public static final int MAX_EXTRACTED_CHARACTERS = 20000;
    private static final int MAX_CANDIDATE_IMAGES = 8;
    private static final int MAX_SCRIPT_SNIPPET_CHARS = 6000;

    private static final List<String> LABEL_IMAGE_KEYWORDS = List.of(
            "nutrition", "nutrient", "ingredient", "label", "back", "info",
            "fact", "macro", "allergen", "panel", "table", "fssai", "supplement"
    );

    private static final List<String> NON_PRODUCT_CONTAINER_KEYWORDS = List.of(
            "related", "recommend", "upsell", "cross-sell", "recently-viewed",
            "mega-menu", "megamenu", "cart-drawer", "mini-cart", "review", "testimonial",
            "collection-grid", "announcement", "footer", "header"
    );

    private static final List<String> IGNORED_IMAGE_KEYWORDS = List.of(
            "logo", "icon", "favicon", "avatar", "badge", "payment", "visa",
            "mastercard", "rupay", "upi", "whatsapp", "facebook", "instagram",
            "twitter", "youtube", "pinterest", "linkedin", "1x1", "pixel",
            "spinner", "loader", "placeholder", ".svg", ".ico", "data:image"
    );

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public String extractProductText(String html, String pageUrl) {
        ExtractedWebPage extracted = extractProductContextInternal(html, pageUrl, false);
        return extracted.textContext();
    }

    @Override
    public ExtractedWebPage extractProductContext(String html, String pageUrl) {
        return extractProductContextInternal(html, pageUrl, true);
    }

    private ExtractedWebPage extractProductContextInternal(String html, String pageUrl, boolean allowImagesOnlyFallback) {
        if (html == null || html.isBlank()) {
            throw new InsufficientLabelDataException("Web page HTML is empty");
        }

        Document doc = Jsoup.parse(html, pageUrl != null ? pageUrl : "");

        // 1. Extract Page Title & H1
        String title = doc.title();
        if (title == null || title.isBlank()) {
            Element ogTitle = doc.selectFirst("meta[property=og:title], meta[name=twitter:title]");
            if (ogTitle != null && ogTitle.hasAttr("content")) {
                title = ogTitle.attr("content");
            }
        }
        String h1Text = null;
        Element h1El = doc.selectFirst("h1");
        if (h1El != null) {
            h1Text = h1El.text().trim();
        }

        // 2. Extract Meta Description
        String metaDescription = null;
        Element descEl = doc.selectFirst("meta[name=description], meta[property=og:description], meta[name=twitter:description]");
        if (descEl != null && descEl.hasAttr("content")) {
            metaDescription = descEl.attr("content").trim();
        }

        // 3. Extract JSON-LD Product / NutritionInformation structured data & image URLs
        Map<String, Integer> scoredImages = new LinkedHashMap<>();
        StringBuilder jsonLdBuilder = new StringBuilder();
        Elements jsonLdElements = doc.select("script[type=application/ld+json]");
        for (Element element : jsonLdElements) {
            String data = element.data();
            if (data != null && !data.isBlank()) {
                String trimmed = data.trim();
                if (trimmed.contains("Product") || trimmed.contains("NutritionInformation")
                        || trimmed.contains("Food") || trimmed.contains("@graph")) {
                    jsonLdBuilder.append(trimmed).append("\n\n");
                    extractImagesFromJsonLd(trimmed, pageUrl, scoredImages);
                }
            }
        }

        // 4. Extract embedded storefront hydration JSON (Shopify / Next.js / WooCommerce) BEFORE removing scripts
        String embeddedStorefrontText = extractEmbeddedStorefrontData(doc, pageUrl, scoredImages);

        // 5. Collect candidate product gallery & label images from meta tags and <img> elements
        collectCandidateImages(doc, pageUrl, scoredImages);
        List<String> candidateImages = scoredImages.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(MAX_CANDIDATE_IMAGES)
                .map(Map.Entry::getKey)
                .toList();

        // 6. Clean and Extract Structured Visible Text (preserving table rows and lists)
        doc.select("script, style, noscript, svg, nav, footer, header").remove();

        String visibleText = "";
        if (doc.body() != null) {
            visibleText = extractStructuredBodyText(doc.body());
        }

        // Assemble structured context
        StringBuilder combined = new StringBuilder();
        if (title != null && !title.isBlank()) {
            combined.append("Page Title: ").append(title.trim()).append("\n\n");
        }
        if (h1Text != null && !h1Text.isBlank() && (title == null || !title.contains(h1Text))) {
            combined.append("Main Heading: ").append(h1Text).append("\n\n");
        }
        if (metaDescription != null && !metaDescription.isBlank()) {
            combined.append("Meta Description: ").append(metaDescription).append("\n\n");
        }
        if (jsonLdBuilder.length() > 0) {
            combined.append("Structured Data (JSON-LD):\n").append(jsonLdBuilder.toString().trim()).append("\n\n");
        }
        if (!embeddedStorefrontText.isBlank()) {
            combined.append("Embedded Product Data:\n").append(embeddedStorefrontText).append("\n\n");
        }
        if (!visibleText.isBlank()) {
            combined.append("Visible Page Content:\n").append(visibleText).append("\n");
        }

        boolean hasStructuredData = (title != null && !title.isBlank())
                || (metaDescription != null && !metaDescription.isBlank())
                || (jsonLdBuilder.length() > 0)
                || !embeddedStorefrontText.isBlank();

        boolean hasImages = !candidateImages.isEmpty();

        if (!hasStructuredData && visibleText.length() < 20 && !(allowImagesOnlyFallback && hasImages)) {
            throw new InsufficientLabelDataException("Insufficient food label data found on the web page");
        }

        String result = combined.toString().trim();
        if (result.length() < 20 && !(allowImagesOnlyFallback && hasImages)) {
            throw new InsufficientLabelDataException("Insufficient food label data found on the web page");
        }

        if (result.length() > MAX_EXTRACTED_CHARACTERS) {
            result = result.substring(0, MAX_EXTRACTED_CHARACTERS);
        }

        return new ExtractedWebPage(result, candidateImages);
    }

    private String extractStructuredBodyText(Element body) {
        StringBuilder sb = new StringBuilder();

        // Format tables explicitly so nutrition rows stay intact
        for (Element table : body.select("table")) {
            StringBuilder tableText = new StringBuilder();
            for (Element row : table.select("tr")) {
                List<String> cells = new ArrayList<>();
                for (Element cell : row.select("th, td")) {
                    String text = cell.text().replaceAll("\\s+", " ").trim();
                    if (!text.isEmpty()) {
                        cells.add(text);
                    }
                }
                if (!cells.isEmpty()) {
                    tableText.append(String.join(" | ", cells)).append("\n");
                }
            }
            if (tableText.length() > 0) {
                table.text("\n[TABLE]\n" + tableText + "[/TABLE]\n");
            }
        }

        // Preserve block boundaries for lists, headings, and paragraphs
        body.select("br").append("\\n");
        body.select("p, li, h1, h2, h3, h4, h5, h6, div, section, article").forEach(el -> {
            if (!el.ownText().isBlank()) {
                el.appendText(" ");
            }
        });

        String raw = body.text().replace("\\n", "\n");
        // Append meaningful img alt texts if they describe ingredients/nutrition
        for (Element img : body.select("img[alt]")) {
            String alt = img.attr("alt").trim();
            if (alt.length() > 15 && containsFoodKeyword(alt)) {
                sb.append("Image Description: ").append(alt).append("\n");
            }
        }

        String cleaned = raw.replaceAll("[ \\t\\x0B\\f\\r]+", " ")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();

        if (sb.length() > 0) {
            return cleaned + "\n\n" + sb.toString().trim();
        }
        return cleaned;
    }

    private String extractEmbeddedStorefrontData(Document doc, String pageUrl, Map<String, Integer> scoredImages) {
        StringBuilder sb = new StringBuilder();
        Elements scriptEls = doc.select("script#__NEXT_DATA__, script[type=application/json], script:not([src])");

        for (Element script : scriptEls) {
            if (sb.length() >= MAX_SCRIPT_SNIPPET_CHARS) break;
            String type = script.attr("type");
            if ("application/ld+json".equalsIgnoreCase(type)) continue;

            String data = script.data();
            if (data == null || data.isBlank() || data.length() > 500_000) continue;

            String lower = data.toLowerCase(Locale.ROOT);
            boolean hasRelevantKeywords = lower.contains("ingredient")
                    || lower.contains("nutrition")
                    || lower.contains("energy")
                    || lower.contains("protein")
                    || lower.contains("carbohydrate")
                    || lower.contains("serving")
                    || (lower.contains("\"images\"") && lower.contains("\"product\""));

            if (!hasRelevantKeywords) continue;

            // Try parsing JSON blocks cleanly to strip HTML tags inside product descriptions
            String trimmed = data.trim();
            if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                try {
                    JsonNode root = objectMapper.readTree(trimmed);
                    collectJsonProductDetails(root, pageUrl, scoredImages, sb, 0);
                    continue;
                } catch (Exception ignored) {
                }
            }

            // Fallback: extract compact window around relevant keyword
            int idx = findFirstKeywordIndex(lower);
            if (idx >= 0) {
                int start = Math.max(0, idx - 250);
                int end = Math.min(data.length(), idx + 1200);
                String snippet = Jsoup.parse(data.substring(start, end)).text()
                        .replaceAll("\\s+", " ").trim();
                if (!snippet.isBlank()) {
                    sb.append(snippet).append("\n");
                }
            }
        }

        String res = sb.toString().trim();
        return res.length() > MAX_SCRIPT_SNIPPET_CHARS ? res.substring(0, MAX_SCRIPT_SNIPPET_CHARS) : res;
    }

    private void collectJsonProductDetails(JsonNode node, String pageUrl, Map<String, Integer> scoredImages, StringBuilder sb, int depth) {
        if (node == null || depth > 8 || sb.length() >= MAX_SCRIPT_SNIPPET_CHARS) return;

        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext() && sb.length() < MAX_SCRIPT_SNIPPET_CHARS) {
                Map.Entry<String, JsonNode> entry = fields.next();
                String key = entry.getKey();
                String keyLower = key.toLowerCase(Locale.ROOT);
                JsonNode val = entry.getValue();

                if (val.isTextual()) {
                    String text = val.asText();
                    if ((keyLower.contains("image") || keyLower.equals("src") || keyLower.equals("url"))
                            && isLikelyImageUrl(text)) {
                        addScoredImage(scoredImages, resolveUrl(pageUrl, text), 6);
                    } else if (keyLower.contains("description") || keyLower.contains("body_html")
                            || keyLower.contains("ingredient") || keyLower.contains("nutrition")
                            || containsFoodKeyword(text)) {
                        String plain = Jsoup.parse(text).text().replaceAll("\\s+", " ").trim();
                        if (plain.length() > 10 && plain.length() < 3000) {
                            sb.append(key).append(": ").append(plain).append("\n");
                        }
                    }
                } else {
                    collectJsonProductDetails(val, pageUrl, scoredImages, sb, depth + 1);
                }
            }
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                if (sb.length() >= MAX_SCRIPT_SNIPPET_CHARS) break;
                collectJsonProductDetails(child, pageUrl, scoredImages, sb, depth + 1);
            }
        }
    }

    private void extractImagesFromJsonLd(String jsonLd, String pageUrl, Map<String, Integer> scoredImages) {
        try {
            JsonNode root = objectMapper.readTree(jsonLd);
            findImageNodes(root, pageUrl, scoredImages, 0);
        } catch (Exception ignored) {
        }
    }

    private void findImageNodes(JsonNode node, String pageUrl, Map<String, Integer> scoredImages, int depth) {
        if (node == null || depth > 6) return;
        if (node.isObject()) {
            if (node.has("image")) {
                JsonNode img = node.get("image");
                extractImageValue(img, pageUrl, scoredImages);
            }
            node.fields().forEachRemaining(e -> findImageNodes(e.getValue(), pageUrl, scoredImages, depth + 1));
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                findImageNodes(child, pageUrl, scoredImages, depth + 1);
            }
        }
    }

    private void extractImageValue(JsonNode imgNode, String pageUrl, Map<String, Integer> scoredImages) {
        if (imgNode == null) return;
        if (imgNode.isTextual()) {
            addScoredImage(scoredImages, resolveUrl(pageUrl, imgNode.asText()), 6);
        } else if (imgNode.isArray()) {
            for (JsonNode item : imgNode) {
                extractImageValue(item, pageUrl, scoredImages);
            }
        } else if (imgNode.isObject() && imgNode.has("url") && imgNode.get("url").isTextual()) {
            addScoredImage(scoredImages, resolveUrl(pageUrl, imgNode.get("url").asText()), 6);
        }
    }

    private void collectCandidateImages(Document doc, String pageUrl, Map<String, Integer> scoredImages) {
        for (Element meta : doc.select("meta[property=og:image], meta[property=og:image:secure_url], meta[name=twitter:image]")) {
            String content = meta.attr("content");
            addScoredImage(scoredImages, resolveUrl(pageUrl, content), 5);
        }

        for (Element img : doc.select("img")) {
            String rawUrl = pickBestImgSrc(img);
            if (rawUrl == null || rawUrl.isBlank()) continue;

            String resolved = resolveUrl(pageUrl, rawUrl);
            if (resolved == null) continue;

            int score = scoreProductImage(img, resolved);
            if (score > 0) {
                addScoredImage(scoredImages, resolved, score);
            }
        }
    }

    private String pickBestImgSrc(Element img) {
        String srcset = img.hasAttr("srcset") ? img.attr("srcset") : img.attr("data-srcset");
        if (srcset != null && !srcset.isBlank()) {
            String[] parts = srcset.split(",");
            String bestUrl = null;
            int bestWidth = -1;
            for (String part : parts) {
                String[] tokens = part.trim().split("\\s+");
                if (tokens.length >= 1 && !tokens[0].isBlank()) {
                    int w = 0;
                    if (tokens.length >= 2 && tokens[1].endsWith("w")) {
                        try {
                            w = Integer.parseInt(tokens[1].substring(0, tokens[1].length() - 1));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                    if (w >= bestWidth) {
                        bestWidth = w;
                        bestUrl = tokens[0];
                    }
                }
            }
            if (bestUrl != null) return bestUrl;
        }

        for (String attr : List.of("data-zoom-image", "data-large_image", "data-src", "data-lazy-src", "data-original", "src")) {
            if (img.hasAttr(attr)) {
                String val = img.attr(attr).trim();
                if (!val.isEmpty() && !val.startsWith("data:")) {
                    return val;
                }
            }
        }
        return null;
    }

    private int scoreProductImage(Element img, String resolvedUrl) {
        String lowerUrl = resolvedUrl.toLowerCase(Locale.ROOT);
        String alt = img.attr("alt").toLowerCase(Locale.ROOT);
        String title = img.attr("title").toLowerCase(Locale.ROOT);
        String cls = img.className().toLowerCase(Locale.ROOT);
        String combined = lowerUrl + " " + alt + " " + title + " " + cls;

        for (String ignored : IGNORED_IMAGE_KEYWORDS) {
            if (combined.contains(ignored)) {
                return 0;
            }
        }

        // Skip tiny thumbnails declared with explicit small dimensions
        if (isTinyDimension(img.attr("width")) || isTinyDimension(img.attr("height"))) {
            return 0;
        }

        // Skip images sitting inside related-product, upsell, review, nav, or cart containers
        Element parent = img.parent();
        boolean inProductMediaContainer = false;
        for (int i = 0; i < 6 && parent != null; i++) {
            String pCls = (parent.className() + " " + parent.id()).toLowerCase(Locale.ROOT);
            for (String skip : NON_PRODUCT_CONTAINER_KEYWORDS) {
                if (pCls.contains(skip)) {
                    return 0;
                }
            }
            if (pCls.contains("product__media") || pCls.contains("product-gallery")
                    || pCls.contains("product-media") || pCls.contains("gallery")
                    || pCls.contains("carousel") || pCls.contains("swiper")) {
                inProductMediaContainer = true;
            }
            parent = parent.parent();
        }

        int score = 1;
        for (String kw : LABEL_IMAGE_KEYWORDS) {
            if (combined.contains(kw)) {
                score += 10;
            }
        }
        if (inProductMediaContainer) {
            score += 6;
        } else if (lowerUrl.contains("/cdn/shop/") || lowerUrl.contains("cdn.shopify.com")) {
            score += 3;
        }
        return score;
    }

    private boolean isTinyDimension(String attr) {
        if (attr == null || attr.isBlank()) return false;
        try {
            int val = Integer.parseInt(attr.replaceAll("[^0-9]", ""));
            return val > 0 && val < 80;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private void addScoredImage(Map<String, Integer> scoredImages, String url, int score) {
        if (url == null || url.isBlank()) return;
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return;
        for (String ignored : IGNORED_IMAGE_KEYWORDS) {
            if (lower.contains(ignored)) return;
        }
        scoredImages.merge(url, score, Math::max);
    }

    private String resolveUrl(String pageUrl, String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) return null;
        String trimmed = rawUrl.trim()
                .replace("_{width}x", "_1200x")
                .replace("{width}", "1200");
        if (trimmed.startsWith("data:") || trimmed.startsWith("javascript:")) return null;
        if (trimmed.startsWith("//")) {
            trimmed = "https:" + trimmed;
        }
        try {
            if (pageUrl != null && !pageUrl.isBlank()) {
                return URI.create(pageUrl).resolve(trimmed).toString();
            }
            return URI.create(trimmed).toString();
        } catch (Exception e) {
            return null;
        }
    }

    private boolean isLikelyImageUrl(String text) {
        if (text == null) return false;
        String lower = text.toLowerCase(Locale.ROOT);
        return (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("//"))
                && (lower.contains(".jpg") || lower.contains(".jpeg") || lower.contains(".png") || lower.contains(".webp"));
    }

    private boolean containsFoodKeyword(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.contains("ingredient") || lower.contains("nutrition") || lower.contains("energy")
                || lower.contains("protein") || lower.contains("sugar") || lower.contains("allergen");
    }

    private int findFirstKeywordIndex(String lower) {
        int best = -1;
        for (String kw : List.of("ingredient", "nutrition", "protein", "carbohydrate")) {
            int idx = lower.indexOf(kw);
            if (idx >= 0 && (best == -1 || idx < best)) {
                best = idx;
            }
        }
        return best;
    }
}
