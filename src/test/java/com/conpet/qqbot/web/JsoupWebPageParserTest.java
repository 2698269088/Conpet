package com.conpet.qqbot.web;

import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsoupWebPageParserTest {
    private final JsoupWebPageParser parser = new JsoupWebPageParser(new OkHttpClient());

    @Test
    void stripsScriptsStylesAndNavigationAndExtractsArticleAndImages() {
        String html = """
                <html><head>
                  <title>页面标题</title>
                  <meta name="description" content="页面摘要">
                  <style>.hidden { display:none } body { color:red }</style>
                  <script>window.secret = "脚本内容";</script>
                </head><body>
                  <nav>导航菜单</nav>
                  <article>
                    <h1>文章标题</h1>
                    <p>第一段正文，包含足够多的内容用于识别为正文区域。</p>
                    <p>第二段正文内容。</p>
                    <img src="/images/cover.png" alt="封面" width="640" height="360">
                    <img data-src="https://cdn.example.com/lazy.jpg" src="data:image/gif;base64,R0lGOD" alt="懒加载图片">
                    <img src="/images/cover.png" alt="重复图片">
                  </article>
                  <aside>侧边栏广告</aside>
                  <footer>页脚版权</footer>
                </body></html>
                """;

        WebPageContent page = parser.parseHtml("https://example.com/posts/1", html);

        assertEquals("页面标题", page.title());
        assertEquals("页面摘要", page.description());
        assertTrue(page.text().contains("## 文章标题"));
        assertTrue(page.text().contains("第一段正文"));
        assertTrue(page.text().contains("第二段正文"));
        assertFalse(page.text().contains("脚本内容"));
        assertFalse(page.text().contains("display:none"));
        assertFalse(page.text().contains("导航菜单"));
        assertFalse(page.text().contains("侧边栏广告"));
        assertFalse(page.text().contains("页脚版权"));
        assertEquals(2, page.images().size());
        assertEquals("https://example.com/images/cover.png", page.images().get(0).url());
        assertEquals("封面", page.images().get(0).alt());
        assertEquals(640, page.images().get(0).width());
        assertEquals("https://cdn.example.com/lazy.jpg", page.images().get(1).url());
        assertFalse(page.truncated());
    }

    @Test
    void rejectsPrivateLocalAndUnsupportedTargets() {
        assertThrows(WebPageParseException.class, () -> parser.parse("http://127.0.0.1/admin"));
        assertThrows(WebPageParseException.class, () -> parser.parse("http://localhost:8080/"));
        assertThrows(WebPageParseException.class, () -> parser.parse("http://192.168.1.10/"));
        assertThrows(WebPageParseException.class, () -> parser.parse("http://169.254.169.254/latest/meta-data"));
        assertThrows(WebPageParseException.class, () -> parser.parse("http://[::1]/"));
        assertThrows(WebPageParseException.class, () -> parser.parse("file:///C:/Windows/win.ini"));
        assertThrows(WebPageParseException.class, () -> parser.parse("https://example.com:8443/"));
    }

    @Test
    void followsValidatedRedirectsAndRejectsNonHtmlAndOversizedResponses() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        try {
            JsoupWebPageParser localParser = new JsoupWebPageParser(new OkHttpClient(), true);
            server.enqueue(new MockResponse().setResponseCode(302).addHeader("Location", "/final"));
            server.enqueue(new MockResponse().setHeader("Content-Type", "text/html; charset=utf-8")
                    .setBody("<html><head><title>重定向页面</title></head><body><main><p>重定向后的正文内容。</p></main></body></html>"));
            WebPageContent page = localParser.parse(server.url("/start").toString());
            assertEquals("重定向页面", page.title());
            assertTrue(page.text().contains("重定向后的正文内容"));
            assertEquals("/start", server.takeRequest().getPath());
            assertEquals("/final", server.takeRequest().getPath());

            server.enqueue(new MockResponse().setHeader("Content-Type", "application/pdf").setBody("%PDF"));
            assertThrows(WebPageParseException.class, () -> localParser.parse(server.url("/file").toString()));

            server.enqueue(new MockResponse().setHeader("Content-Type", "text/html")
                    .setBody("x".repeat(2 * 1024 * 1024 + 10)).throttleBody(64 * 1024, 1, TimeUnit.MILLISECONDS));
            assertThrows(WebPageParseException.class, () -> localParser.parse(server.url("/large").toString()));
        } finally {
            server.shutdown();
        }
    }
}
