package com.vayro.browser.extensions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchPatternTest {

    @Test fun validatesWebExtensionPatterns() {
        assertTrue(MatchPattern.isValid("*://*.example.com/*"))
        assertTrue(MatchPattern.isValid("https://example.com/path/*"))
        assertTrue(MatchPattern.isValid("<all_urls>"))
        assertFalse(MatchPattern.isValid("example.com"))
        assertFalse(MatchPattern.isValid("ftp://example.com/*"))
        assertFalse(MatchPattern.isValid("*://exa*mple.com/*"))
    }

    @Test fun detectsAllSitesPatterns() {
        assertTrue(MatchPattern.isAllSites("<all_urls>"))
        assertTrue(MatchPattern.isAllSites("*://*/*"))
        assertTrue(MatchPattern.isAllSites("https://*/*"))
        assertFalse(MatchPattern.isAllSites("*://*.example.com/*"))
    }

    @Test fun userInputBecomesPatterns() {
        assertEquals("*://*.example.com/*", MatchPattern.fromUserInput("example.com"))
        // رابط كامل صالح يُحفظ كما كتبه المستخدم تماماً (يطابق تلك الصفحة فقط)، ولا نخمّن نيته
        assertEquals("https://www.Example.com/page", MatchPattern.fromUserInput("  https://www.Example.com/page "))
        assertEquals("https://a.com/x/*", MatchPattern.fromUserInput("https://a.com/x/*"))
        assertNull(MatchPattern.fromUserInput("bad host"))
        assertNull(MatchPattern.fromUserInput("localhost"))
        assertNull(MatchPattern.fromUserInput(""))
    }

    @Test fun parseLinesSeparatesValidFromInvalidAndDedupes() {
        val (valid, invalid) = MatchPattern.parseLines("a.com\nb.com\n\nbad host\na.com")
        assertEquals(listOf("*://*.a.com/*", "*://*.b.com/*"), valid)
        assertEquals(listOf("bad host"), invalid)
    }
}

class ScriptRiskTest {

    @Test fun benignScriptOnOneSiteHasNoFlags() {
        assertTrue(ScriptRisk.assess(listOf("*://*.example.com/*"), "document.title = 'x';").isEmpty())
    }

    @Test fun allSitesIsFlaggedEvenWithoutCode() {
        assertTrue(RiskFlag.ALL_SITES in ScriptRisk.assess(listOf("<all_urls>"), ""))
        assertTrue(RiskFlag.ALL_SITES in ScriptRisk.assess(emptyList(), ""))
    }

    @Test fun flagsRiskyApis() {
        val sites = listOf("*://*.example.com/*")
        assertTrue(RiskFlag.NETWORK in ScriptRisk.assess(sites, "fetch('https://x.test')"))
        assertTrue(RiskFlag.COOKIES in ScriptRisk.assess(sites, "var c = document.cookie"))
        assertTrue(RiskFlag.EVAL in ScriptRisk.assess(sites, "eval('1+1')"))
        assertTrue(RiskFlag.PASSWORD in ScriptRisk.assess(sites, "input[type=password]"))
        assertTrue(RiskFlag.EXTERNAL in ScriptRisk.assess(sites, "document.createElement('script')"))
    }
}

class TemplatesTest {

    @Test fun hideElementsBuildsOneRule() {
        val (css, bad) = Templates.hideElements(".banner\n#ad")
        assertNull(bad)
        assertEquals(".banner,\n#ad { display: none !important; }", css)
    }

    @Test fun hideElementsRejectsDangerousSelectors() {
        assertEquals("a{b}", Templates.hideElements("a{b}").second)
        assertEquals("url(x)", Templates.hideElements("url(x)").second)
        assertEquals("", Templates.hideElements("  \n ").second) // لا شيء مُدخل
        assertNull(Templates.hideElements("  \n ").first)
    }

    @Test fun textSizeIsClamped() {
        assertEquals("html { font-size: 300% !important; }", Templates.textSize(999))
        assertEquals("html { font-size: 50% !important; }", Templates.textSize(1))
        assertEquals("html { font-size: 130% !important; }", Templates.textSize(130))
    }

    @Test fun videoTemplateControlsPlaybackRateWithoutRiskyApis() {
        val js = Templates.videoSpeedControls()
        assertTrue(js.contains("playbackRate"))
        assertTrue(js.contains("toDataURL")) // زر التقاط الإطار
        // القالب نفسه لا يستعمل شبكة ولا كوكيز ولا eval (لا يرفع تنبيهات الصلاحيات إلا نطاق المواقع)
        assertTrue(ScriptRisk.assess(listOf("*://*.example.com/*"), js).isEmpty())
    }

    @Test fun darkAndScrollTemplatesProduceCode() {
        assertTrue(Templates.darkMode().contains("invert(1)"))
        assertTrue(Templates.scrollTopButton().contains("scrollTo"))
    }
}

class ScriptCodecTest {

    private val sample = UserScript(
        7, "Test", listOf("*://*.a.com/*"), "p{color:red}", "console.log(1)", RunAt.END, true, null, 1L
    )

    @Test fun roundTripKeepsContentAndComesBackDisabled() {
        val decoded = ScriptCodec.decode(ScriptCodec.encode(sample), now = 99L)!!
        assertEquals("Test", decoded.name)
        assertEquals(listOf("*://*.a.com/*"), decoded.matches)
        assertEquals("p{color:red}", decoded.css)
        assertEquals("console.log(1)", decoded.js)
        assertEquals(RunAt.END, decoded.runAt)
        assertFalse(decoded.enabled) // المستورَدة معطّلة حتى يراجعها المستخدم
        assertEquals(0L, decoded.id)
        assertEquals(99L, decoded.createdAt)
    }

    @Test fun rejectsInvalidInput() {
        assertNull(ScriptCodec.decode("not json"))
        assertNull(ScriptCodec.decode("""{"name":"x","css":"a","matches":["*://*.a.com/*"]}""")) // بلا علامة فايرو
        assertNull(ScriptCodec.decode("""{"vayro_extension":1,"name":"x","css":"a","matches":["bad"]}""")) // لا نمط صالح
        assertNull(ScriptCodec.decode("""{"vayro_extension":1,"name":"x","matches":["*://*.a.com/*"]}""")) // لا css ولا js
        assertNull(ScriptCodec.decode("""{"vayro_extension":1,"name":"","css":"a","matches":["*://*.a.com/*"]}""")) // اسم فارغ
    }

    @Test fun configContainsOnlyEnabledScripts() {
        val off = sample.copy(id = 8, enabled = false)
        val config = ExtensionConfig.build(listOf(sample, off))
        val scripts = config.getJSONArray("scripts")
        assertEquals(1, scripts.length())
        assertEquals(7L, scripts.getJSONObject(0).getLong("id"))
        assertEquals("document_end", scripts.getJSONObject(0).getString("runAt"))
    }
}
