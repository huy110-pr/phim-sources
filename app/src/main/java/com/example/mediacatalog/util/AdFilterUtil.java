package com.example.mediacatalog.util;

import java.util.Locale;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;

/**
 * Bộ lọc quảng cáo/cá độ dùng chung cho MainActivity, UpdateCheckWorker, WebViewActivity và DnsVpnService.
 * Link được so theo TÊN MIỀN, tiêu đề được so theo NGUYÊN TỪ để tránh chặn nhầm.
 */
public class AdFilterUtil {

    /** Chặn đúng miền này và mọi miền con của nó. */
    private static final String[] AD_HOSTS = {
            // Mạng quảng cáo, theo dõi
            "doubleclick.net", "googleadservices.com", "googlesyndication.com",
            "google-analytics.com", "adservice.google.com", "imasdk.googleapis.com",
            "ads.youtube.com", "facebook.net", "amazon-adsystem.com",
            "taboola.com", "outbrain.com", "criteo.com", "adnxs.com",
            "adserver.com", "adtech.com", "advertising.com", "adsrvr.org",
            "adsymptotic.com", "adzerk.net", "appnexus.com", "casalemedia.com",
            "contextweb.com", "exelator.com", "indexexchange.com", "lijit.com",
            "moatads.com", "openx.net", "pubmatic.com", "rubiconproject.com",
            "sharethrough.com", "sovrn.com", "spotxchange.com", "tremorhub.com",
            "triplelift.com", "turn.com", "yieldmo.com", "scorecardresearch.com",
            "chartbeat.com",
            // Link rút gọn kiếm tiền
            "adf.ly", "shorte.st", "linkbucks.com", "exe.io", "ouo.io",
            "shink.me", "won.pe"
    };

    /** Nhà cái: chặn khi một phần của tên miền bắt đầu bằng tên này. */
    private static final String[] GAMBLING_BRANDS = {
            "188bet", "fun88", "m88", "w88", "sbobet", "bet365", "dafabet",
            "12bet", "vn88", "sin88", "jun88", "789bet", "abc8", "bong88"
    };

    /** Token class/id dùng cho JS ẩn phần tử quảng cáo trong WebViewActivity. */
    private static final String[] JS_AD_TOKENS = {
            "ad", "ads", "advertisement", "advert", "banner", "popup", "popunder",
            "googleads", "doubleclick", "googlesyndication", "pagead", "imasdk",
            "videoads", "preroll", "midroll", "postroll", "sponsored", "sponsor",
            "baccarat", "casino", "gambling"
    };

    /** Chỉ giữ từ đặc trưng cho quảng cáo, không giữ từ hay gặp trong tên phim. */
    private static final Pattern AD_TITLE = Pattern.compile(
            "(?<![\\p{L}\\p{M}\\p{N}])(" +
                    "quảng cáo|advertisement|sponsored|khuyến mãi|khuyến mại|" +
                    "hotdeal|coupon|voucher|nạp tiền|rút tiền|cá cược|cacuoc|nhà cái|" +
                    String.join("|", GAMBLING_BRANDS) +
                    ")(?![\\p{L}\\p{M}\\p{N}])",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private AdFilterUtil() {
    }

    /** Trả về true nếu link/title bị coi là quảng cáo hoặc cá độ, cần bỏ qua. */
    public static boolean isAd(String title, String link) {
        return isAdDomain(link) || isAdTitle(title);
    }

    public static boolean isAdDomain(String link) {
        if (link == null) return false;
        HttpUrl url = HttpUrl.parse(link);
        if (url == null) return false;

        String host = url.host();
        if (isBlockedHost(host)) return true;

        // Miền bình thường nhưng đường dẫn là quảng cáo
        String path = url.encodedPath();
        if (isSameOrSubdomain(host, "facebook.com")) {
            return path.equals("/tr") || path.startsWith("/tr/");
        }
        if (isSameOrSubdomain(host, "youtube.com")) {
            return path.startsWith("/pagead/") || path.startsWith("/api/ads");
        }
        if (isSameOrSubdomain(host, "google.com")) {
            return path.startsWith("/pagead/");
        }
        return false;
    }

    /** Kiểm tra trực tiếp theo tên miền (dùng cho DNS VPN và URL). */
    public static boolean isBlockedHost(String rawHost) {
        if (rawHost == null || rawHost.isEmpty()) return false;
        String host = rawHost.toLowerCase(Locale.ROOT);
        while (host.endsWith(".")) {
            host = host.substring(0, host.length() - 1);
        }
        if (host.isEmpty()) return false;

        for (String adHost : AD_HOSTS) {
            if (isSameOrSubdomain(host, adHost)) return true;
        }
        for (String label : host.split("\\.")) {
            for (String brand : GAMBLING_BRANDS) {
                if (label.startsWith(brand)) return true;
            }
        }
        return false;
    }

    public static boolean isAdTitle(String title) {
        return title != null && AD_TITLE.matcher(title).find();
    }

    /** Script JS ẩn phần tử/iframe quảng cáo sinh trực tiếp từ danh sách tập trung. */
    public static String buildWebViewAdBlockScript() {
        String adHostsJs = toJsArray(AD_HOSTS);
        String gamblingJs = toJsArray(GAMBLING_BRANDS);
        String tokensJs = toJsArray(JS_AD_TOKENS);

        return "(function() {" +
                "try {" +
                "  var adTokens = " + tokensJs + ".concat(" + gamblingJs + ");" +
                "  var adHosts = " + adHostsJs + ";" +
                "  var gamblingBrands = " + gamblingJs + ";" +
                "  function hasAdToken(str) {" +
                "    if (!str) return false;" +
                "    var tokens = String(str).toLowerCase().replace(/[-_]/g, ' ').split(/\\s+/);" +
                "    for (var i = 0; i < tokens.length; i++) {" +
                "      if (adTokens.indexOf(tokens[i]) !== -1) return true;" +
                "    }" +
                "    return false;" +
                "  }" +
                "  function isBlockedHost(urlStr) {" +
                "    try {" +
                "      var host = new URL(urlStr, location.href).hostname.toLowerCase();" +
                "      for (var i = 0; i < adHosts.length; i++) {" +
                "        var d = adHosts[i];" +
                "        if (host === d || host.endsWith('.' + d)) return true;" +
                "      }" +
                "      var labels = host.split('.');" +
                "      for (var j = 0; j < labels.length; j++) {" +
                "        for (var k = 0; k < gamblingBrands.length; k++) {" +
                "          if (labels[j].indexOf(gamblingBrands[k]) === 0) return true;" +
                "        }" +
                "      }" +
                "    } catch(e) {}" +
                "    return false;" +
                "  }" +
                "  var all = document.querySelectorAll('*');" +
                "  for (var i = 0; i < all.length; i++) {" +
                "    var el = all[i];" +
                "    var tag = el.tagName ? el.tagName.toLowerCase() : '';" +
                "    if (tag === 'html' || tag === 'body' || tag === 'head' || tag === 'script' || tag === 'style') continue;" +
                "    if (el.children && el.children.length > 6) continue;" +
                "    var cls = (typeof el.className === 'string') ? el.className : '';" +
                "    if (hasAdToken(el.id) || hasAdToken(cls)) {" +
                "      el.style.setProperty('display', 'none', 'important');" +
                "    }" +
                "  }" +
                "  var iframes = document.querySelectorAll('iframe');" +
                "  for (var m = 0; m < iframes.length; m++) {" +
                "    var src = iframes[m].src || '';" +
                "    if (src && isBlockedHost(src)) {" +
                "      iframes[m].style.setProperty('display', 'none', 'important');" +
                "    }" +
                "  }" +
                "} catch(e) {}" +
                "})();";
    }

    private static String toJsArray(String[] items) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.length; i++) {
            if (i > 0) sb.append(',');
            sb.append('\'').append(items[i].replace("'", "\\'")).append('\'');
        }
        sb.append(']');
        return sb.toString();
    }

    private static boolean isSameOrSubdomain(String host, String domain) {
        return host.equals(domain) || host.endsWith("." + domain);
    }
}
