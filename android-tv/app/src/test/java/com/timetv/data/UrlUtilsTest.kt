package com.timetv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlUtilsTest {
    @Test
    fun resolvesRelativeScriptAgainstSubscriptionDirectory() {
        assertEquals(
            "https://config.example/tvbox/js/demo.js",
            UrlUtils.resolve("https://config.example/tvbox/config.json", "./js/demo.js")
        )
        assertEquals(
            "https://config.example/config/demo.py",
            UrlUtils.resolve("https://config.example/config/tv.json", "demo.py")
        )
    }

    @Test
    fun resolvesSpiderSpecWithoutDroppingMd5() {
        assertEquals(
            "https://config.example/tvbox/spider.jar;md5;0123456789abcdef0123456789abcdef",
            UrlUtils.resolveSpec(
                "./spider.jar;md5;0123456789abcdef0123456789abcdef",
                "https://config.example/tvbox/config.json"
            )
        )
    }

    @Test
    fun completesSourceImageUrls() {
        val base = "https://source.example/api.php/provide/vod"
        assertEquals(
            "https://source.example/upload/a.jpg",
            UrlUtils.imageUrl(base, "/upload/a.jpg")
        )
        assertEquals(
            "https://source.example/upload/a.jpg",
            UrlUtils.imageUrl(base, "upload/a.jpg")
        )
        assertEquals(
            "https://img.example/a.jpg",
            UrlUtils.imageUrl(base, "//img.example/a.jpg")
        )
        assertEquals(
            "https://img.example/a.jpg",
            UrlUtils.imageUrl(base, "https://img.example/a.jpg")
        )
        assertEquals(
            "http://source.example/upload/a.jpg",
            UrlUtils.imageUrl("source.example", "upload/a.jpg")
        )
    }

    @Test
    fun recognizesDirectScriptAndJarEntries() {
        assertTrue(UrlUtils.isScriptApi("./demo.js"))
        assertTrue(UrlUtils.isScriptApi("https://cdn.example/a.py?token=1"))
        assertFalse(UrlUtils.isScriptApi("csp_Demo"))
        assertTrue(UrlUtils.isJarApi("https://cdn.example/spider.jar"))
    }

    @Test
    fun sourceSiteChoosesBuiltInRuntimeFromConfiguration() {
        val js = SourceSite(
            key = "k:js", name = "JS", type = 3, api = "./demo.js",
            subscription = "https://config.example/tv.json"
        )
        val py = SourceSite(
            key = "k:py", name = "PY", type = 3, api = "./demo.py",
            subscription = "https://config.example/tv.json"
        )
        val dex = SourceSite(
            key = "k:dex", name = "DEX", type = 3, api = "csp_Demo",
            subscription = "https://config.example/tv.json",
            spider = "https://cdn.example/spider.jar;md5;abc"
        )
        val broken = SourceSite(
            key = "k:bad", name = "BAD", type = 3, api = "csp_Demo",
            subscription = "https://config.example/tv.json"
        )

        assertEquals(ScriptKind.JAVASCRIPT, js.scriptKind)
        assertEquals("https://config.example/demo.js", js.resolvedScriptUrl)
        assertEquals(ScriptKind.PYTHON, py.scriptKind)
        assertEquals("https://config.example/demo.py", py.resolvedScriptUrl)
        assertEquals(ScriptKind.DEX, dex.scriptKind)
        assertEquals("https://cdn.example/spider.jar;md5;abc", dex.effectiveDexSpec)
        assertTrue(js.supported && py.supported && dex.supported)
        assertFalse(broken.supported)
    }
}
