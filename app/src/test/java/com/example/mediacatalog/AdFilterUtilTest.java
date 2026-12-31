package com.example.mediacatalog;

import com.example.mediacatalog.util.AdFilterUtil;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AdFilterUtilTest {

    @Test
    public void blocksExactAndSubdomainAdHosts() {
        assertTrue(AdFilterUtil.isBlockedHost("doubleclick.net"));
        assertTrue(AdFilterUtil.isBlockedHost("pagead2.googlesyndication.com"));
        assertTrue(AdFilterUtil.isBlockedHost("SUB.DOUBLECLICK.NET."));
        assertTrue(AdFilterUtil.isAdDomain("https://imasdk.googleapis.com/js/sdkloader/ima3.js"));
    }

    @Test
    public void doesNotBlockLookalikeOrNormalHosts() {
        assertFalse(AdFilterUtil.isBlockedHost("notdoubleclick.net"));
        assertFalse(AdFilterUtil.isBlockedHost("example-movie.com"));
        assertFalse(AdFilterUtil.isBlockedHost("animehay.tv"));
        assertFalse(AdFilterUtil.isAdDomain("https://youtube.com/watch?v=dQw4w9WgXcQ"));
        assertFalse(AdFilterUtil.isAdDomain("https://facebook.com/groups/movies"));
    }

    @Test
    public void blocksAdPathsOnNormalDomains() {
        assertTrue(AdFilterUtil.isAdDomain("https://www.youtube.com/pagead/adview"));
        assertTrue(AdFilterUtil.isAdDomain("https://facebook.com/tr?id=123"));
        assertTrue(AdFilterUtil.isAdDomain("https://www.google.com/pagead/conversion/123"));
    }

    @Test
    public void blocksGamblingBrandLabels() {
        assertTrue(AdFilterUtil.isBlockedHost("188bet.com"));
        assertTrue(AdFilterUtil.isBlockedHost("m.fun88vn.com"));
        assertTrue(AdFilterUtil.isBlockedHost("link.w88abc.net"));
    }

    @Test
    public void distinguishesAdTitlesFromMovieTitles() {
        assertTrue(AdFilterUtil.isAdTitle("Quảng cáo nhà cái uy tín"));
        assertTrue(AdFilterUtil.isAdTitle("Khuyến mãi 100% nạp tiền"));
        assertTrue(AdFilterUtil.isAdTitle("Tham gia 188bet ngay"));

        assertFalse(AdFilterUtil.isAdTitle("Thám Tử Lừng Danh Conan - Tập 1"));
        assertFalse(AdFilterUtil.isAdTitle("Phim Hành Động Hay Nhất 2026"));
        assertFalse(AdFilterUtil.isAdTitle("Quảng Trường Thời Đại"));
    }

    @Test
    public void generatesWebViewAdBlockScriptFromCentralLists() {
        String script = AdFilterUtil.buildWebViewAdBlockScript();
        assertTrue(script.contains("doubleclick.net"));
        assertTrue(script.contains("188bet"));
        assertTrue(script.contains("isBlockedHost"));
    }
}
