package com.conpet.qqbot.web;

import okhttp3.Dns;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class JsoupWebPageParser implements WebPageParser {
    private static final int MAX_REDIRECTS = 3;
    private static final int MAX_RESPONSE_BYTES = 2 * 1024 * 1024;
    private static final int MAX_TEXT_CHARACTERS = 12_000;
    private static final int MAX_IMAGES = 10;
    private static final Set<Integer> ALLOWED_PORTS = Set.of(80, 443);
    private static final String REMOVED_ELEMENTS = "script,style,noscript,template,svg,canvas,iframe,"
            + "object,embed,form,nav,footer,header,aside,button,input,select,textarea";
    private static final String BLOCK_SELECTOR =
            "h1,h2,h3,h4,h5,h6,p,li,pre,blockquote,figcaption";

    private final OkHttpClient httpClient;
    private final boolean allowPrivateNetwork;

    public JsoupWebPageParser(OkHttpClient httpClient) {
        this(httpClient, false);
    }

    JsoupWebPageParser(OkHttpClient httpClient, boolean allowPrivateNetwork) {
        this.allowPrivateNetwork = allowPrivateNetwork;
        this.httpClient = httpClient.newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .build();
    }

    @Override
    public WebPageContent parse(String rawUrl) {
        String candidate = normalizeUrl(rawUrl);
        for (int redirect = 0; redirect <= MAX_REDIRECTS; redirect++) {
            HttpUrl url = validateUrl(candidate, allowPrivateNetwork);
            OkHttpClient routed = httpClient;
            if (!allowPrivateNetwork) {
                List<InetAddress> addresses = resolvePublicAddresses(url.host());
                routed = httpClient.newBuilder()
                        .dns(hostname -> hostname.equalsIgnoreCase(url.host())
                                ? addresses : Dns.SYSTEM.lookup(hostname))
                        .build();
            }
            Request request = new Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (compatible; ConpetBot/1.0)")
                    .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.1")
                    .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.7")
                    .get()
                    .build();
            try (Response response = routed.newCall(request).execute()) {
                if (isRedirect(response.code())) {
                    String location = response.header("Location");
                    if (location == null || location.isBlank() || redirect == MAX_REDIRECTS) {
                        throw new WebPageParseException("网页重定向次数过多或缺少 Location");
                    }
                    HttpUrl next = url.resolve(location.strip());
                    if (next == null) {
                        throw new WebPageParseException("网页重定向地址无效");
                    }
                    candidate = next.toString();
                    continue;
                }
                if (!response.isSuccessful()) {
                    throw new WebPageParseException("网页请求失败，HTTP " + response.code());
                }
                ResponseBody body = response.body();
                if (body == null) {
                    throw new WebPageParseException("网页没有返回内容");
                }
                String contentType = response.header("Content-Type", "");
                if (!isHtmlContentType(contentType)) {
                    throw new WebPageParseException("该链接不是 HTML 网页，暂不支持解析此内容类型");
                }
                long contentLength = body.contentLength();
                if (contentLength > MAX_RESPONSE_BYTES) {
                    throw new WebPageParseException("网页体积超过 2MB 限制");
                }
                byte[] bytes = readLimited(body);
                Document document = Jsoup.parse(
                        new ByteArrayInputStream(bytes), responseCharset(contentType), url.toString()
                );
                return parseHtml(url.toString(), document);
            } catch (IOException e) {
                throw new WebPageParseException("抓取网页失败或超时", e);
            }
        }
        throw new WebPageParseException("网页重定向次数过多");
    }

    public WebPageContent parseHtml(String url, String html) {
        return parseHtml(url, Jsoup.parse(html, url));
    }

    private WebPageContent parseHtml(String url, Document document) {
        document.select(REMOVED_ELEMENTS).remove();
        String title = firstNonBlank(
                document.select("meta[property=og:title]").attr("content"),
                document.title()
        );
        String description = firstNonBlank(
                document.select("meta[name=description]").attr("content"),
                document.select("meta[property=og:description]").attr("content")
        );
        Element contentRoot = chooseContentRoot(document);
        Map<String, WebPageImage> images = new LinkedHashMap<>();
        collectImages(contentRoot, url, images);
        Element body = document.body();
        if (body != null && body != contentRoot && images.size() < MAX_IMAGES) {
            collectImages(body, url, images);
        }
        if (images.size() < MAX_IMAGES) {
            for (Element meta : document.select("meta[property=og:image],meta[name=twitter:image]")) {
                addImage(images, meta.attr("content"), "", title, null, null, url);
            }
        }
        String text = extractText(contentRoot);
        if (text.isBlank()) {
            text = "未能提取到正文内容，页面可能依赖 JavaScript 动态渲染。";
        }
        boolean truncated = text.codePointCount(0, text.length()) > MAX_TEXT_CHARACTERS;
        if (truncated) {
            text = text.substring(0, text.offsetByCodePoints(0, MAX_TEXT_CHARACTERS)).stripTrailing() + "\n…（正文已截断）";
        }
        return new WebPageContent(
                url,
                title,
                description,
                text,
                new ArrayList<>(images.values()).stream().limit(MAX_IMAGES).toList(),
                truncated
        );
    }

    private static Element chooseContentRoot(Document document) {
        Element best = null;
        long bestLength = 0;
        for (Element candidate : document.select("article,main,[role=main],[itemprop=articleBody]")) {
            long length = candidate.text().length();
            if (length > bestLength) {
                best = candidate;
                bestLength = length;
            }
        }
        if (best != null && bestLength >= 80) {
            return best;
        }
        Element body = document.body();
        if (body == null) {
            return document;
        }
        double bestScore = scoreCandidate(body, body.text().length() * 0.7);
        Element scored = body;
        for (Element candidate : body.select("section,div")) {
            int length = candidate.text().length();
            if (length < 80) {
                continue;
            }
            double score = scoreCandidate(candidate, length);
            if (score > bestScore) {
                bestScore = score;
                scored = candidate;
            }
        }
        return scored;
    }

    private static double scoreCandidate(Element candidate, double baseScore) {
        double paragraphLength = 0;
        for (Element paragraph : candidate.select("p")) {
            paragraphLength += paragraph.text().length();
        }
        int linkLength = 0;
        for (Element link : candidate.select("a")) {
            linkLength += link.text().length();
        }
        double linkDensity = candidate.text().isEmpty() ? 1.0 : (double) linkLength / candidate.text().length();
        return baseScore + paragraphLength * 0.6 - linkDensity * 1000;
    }

    private static String extractText(Element root) {
        StringBuilder out = new StringBuilder();
        Elements blocks = root.select(BLOCK_SELECTOR);
        for (Element block : blocks) {
            boolean nested = false;
            for (Element parent : block.parents()) {
                if (parent.is(BLOCK_SELECTOR)) {
                    nested = true;
                    break;
                }
            }
            if (nested) {
                continue;
            }
            String value = block.is("pre") ? block.wholeText().strip() : normalizeWhitespace(block.text());
            if (value.isBlank()) {
                continue;
            }
            String tag = block.tagName().toLowerCase(Locale.ROOT);
            if (tag.matches("h[1-6]")) {
                int level = Math.min(3, Math.max(2, tag.charAt(1) - '0'));
                out.append("#".repeat(level)).append(' ').append(value).append("\n\n");
            } else if ("li".equals(tag)) {
                out.append("- ").append(value).append('\n');
            } else if ("blockquote".equals(tag)) {
                out.append("> ").append(value).append("\n\n");
            } else {
                out.append(value).append("\n\n");
            }
        }
        String text = out.length() > 0 ? out.toString() : normalizeWhitespace(root.text());
        return text.replaceAll("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F]", "")
                .replaceAll("\\n{3,}", "\n\n")
                .strip();
    }

    private static void collectImages(Element root, String baseUrl, Map<String, WebPageImage> images) {
        for (Element img : root.select("img")) {
            String raw = firstNonBlank(
                    img.attr("data-src"),
                    img.attr("data-original"),
                    img.attr("data-lazy-src"),
                    img.attr("src")
            );
            if (raw.isBlank() && !img.attr("srcset").isBlank()) {
                raw = img.attr("srcset").strip().split("[,\\s]+")[0];
            }
            addImage(
                    images,
                    raw,
                    normalizeWhitespace(img.attr("alt")),
                    normalizeWhitespace(img.attr("title")),
                    positiveInt(img.attr("width")),
                    positiveInt(img.attr("height")),
                    baseUrl
            );
            if (images.size() >= MAX_IMAGES) {
                break;
            }
        }
    }

    private static void addImage(
            Map<String, WebPageImage> images,
            String rawUrl,
            String alt,
            String title,
            Integer width,
            Integer height,
            String baseUrl
    ) {
        if (images.size() >= MAX_IMAGES || rawUrl == null || rawUrl.isBlank()) {
            return;
        }
        String stripped = rawUrl.strip();
        if (stripped.startsWith("data:") || stripped.startsWith("javascript:")) {
            return;
        }
        try {
            HttpUrl candidate = HttpUrl.parse(baseUrl) == null ? null : HttpUrl.parse(baseUrl).resolve(stripped);
            if (candidate == null || !("http".equals(candidate.scheme()) || "https".equals(candidate.scheme()))) {
                return;
            }
            images.putIfAbsent(candidate.toString(), new WebPageImage(
                    candidate.toString(), alt == null ? "" : alt, title == null ? "" : title, width, height
            ));
        } catch (IllegalArgumentException ignored) {
            // 忽略畸形图片地址
        }
    }

    private static HttpUrl validateUrl(String rawUrl, boolean allowPrivateNetwork) {
        HttpUrl url;
        try {
            url = HttpUrl.parse(rawUrl);
        } catch (IllegalArgumentException e) {
            throw new WebPageParseException("网页链接格式无效");
        }
        if (url == null || !("http".equals(url.scheme()) || "https".equals(url.scheme()))) {
            throw new WebPageParseException("仅支持 http 或 https 网页链接");
        }
        if (!url.username().isEmpty() || !url.password().isEmpty()) {
            throw new WebPageParseException("网页链接不能包含账号或密码");
        }
        if (allowPrivateNetwork) {
            return url;
        }
        if (!ALLOWED_PORTS.contains(url.port())) {
            throw new WebPageParseException("仅允许访问 80 或 443 端口");
        }
        String host = url.host().toLowerCase(Locale.ROOT);
        if ("localhost".equals(host) || host.endsWith(".localhost") || host.endsWith(".local")
                || host.endsWith(".internal") || host.equals("metadata.google.internal")) {
            throw new WebPageParseException("不允许访问本机或内网地址");
        }
        return url;
    }

    private static List<InetAddress> resolvePublicAddresses(String host) {
        if (isIpLiteral(host)) {
            InetAddress address = parseIpLiteral(host);
            if (!isPublicAddress(address)) {
                throw new WebPageParseException("不允许访问本机、内网或保留地址");
            }
            return List.of(address);
        }
        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(host);
        } catch (UnknownHostException e) {
            throw new WebPageParseException("无法解析网页域名", e);
        }
        if (addresses.length == 0) {
            throw new WebPageParseException("无法解析网页域名");
        }
        for (InetAddress address : addresses) {
            if (!isPublicAddress(address)) {
                throw new WebPageParseException("不允许访问本机、内网或保留地址");
            }
        }
        return Arrays.asList(addresses);
    }

    static boolean isPublicAddress(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] bytes = address.getAddress();
        if (address instanceof Inet4Address) {
            int first = bytes[0] & 0xFF;
            int second = bytes[1] & 0xFF;
            return !(first == 0 || first == 10 || first == 127
                    || first == 100 && second >= 64 && second <= 127
                    || first == 169 && second == 254
                    || first == 172 && second >= 16 && second <= 31
                    || first == 192 && second == 168
                    || first == 192 && second == 0
                    || first == 198 && (second == 18 || second == 19)
                    || first >= 224);
        }
        if (address instanceof Inet6Address) {
            int first = bytes[0] & 0xFF;
            return !(first == 0xFC || first == 0xFD || (bytes[0] & 0xE0) == 0x20 && bytes[1] == 0x01
                    && bytes[2] == 0x0D && bytes[3] == 0xB8);
        }
        return true;
    }

    private static boolean isIpLiteral(String host) {
        return host.contains(":") || host.matches("\\d{1,3}(\\.\\d{1,3}){3}");
    }

    private static InetAddress parseIpLiteral(String host) {
        try {
            return InetAddress.getByName(host);
        } catch (UnknownHostException e) {
            throw new WebPageParseException("网页 IP 地址无效");
        }
    }

    private static byte[] readLimited(ResponseBody body) throws IOException {
        try (InputStream input = body.byteStream(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > MAX_RESPONSE_BYTES) {
                    throw new WebPageParseException("网页体积超过 2MB 限制");
                }
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        }
    }

    private static boolean isRedirect(int code) {
        return code == 301 || code == 302 || code == 303 || code == 307 || code == 308;
    }

    private static boolean isHtmlContentType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return true;
        }
        String lower = contentType.toLowerCase(Locale.ROOT);
        return lower.contains("text/html") || lower.contains("application/xhtml+xml");
    }

    private static String responseCharset(String contentType) {
        if (contentType == null) {
            return null;
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("(?i)charset\\s*=\\s*[\"']?([^;\\s\"']+)")
                .matcher(contentType);
        if (!matcher.find()) {
            return null;
        }
        String charset = matcher.group(1).strip();
        try {
            return java.nio.charset.Charset.isSupported(charset) ? charset : null;
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static String normalizeUrl(String rawUrl) {
        if (rawUrl == null) {
            throw new WebPageParseException("网页链接不能为空");
        }
        String value = rawUrl.strip();
        while (value.endsWith("。") || value.endsWith("，")) {
            value = value.substring(0, value.length() - 1);
        }
        if (value.startsWith("//")) {
            value = "https:" + value;
        } else if (!value.contains("://")) {
            value = "https://" + value;
        }
        return value;
    }

    private static String normalizeWhitespace(String value) {
        return value == null ? "" : value.replace('\u00A0', ' ').replaceAll("\\s+", " ").strip();
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return normalizeWhitespace(value);
            }
        }
        return "";
    }

    private static Integer positiveInt(String value) {
        try {
            int parsed = Integer.parseInt(value.strip().replace("px", ""));
            return parsed > 0 ? parsed : null;
        } catch (Exception ignored) {
            return null;
        }
    }
}
