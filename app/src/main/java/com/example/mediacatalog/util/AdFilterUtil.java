package com.example.mediacatalog.util;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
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

    private static final String PREFS_SETTINGS = "app_settings";
    private static final String KEY_CUSTOM_BLOCKLIST = "custom_ad_blocklist";
    private static volatile Set<String> customBlockedHosts = Collections.emptySet();

    private AdFilterUtil() {
    }

    /** Nạp danh sách domain chặn cá nhân từ SharedPreferences (gọi khi mở app). */
    public static void loadCustomHosts(Context context) {
        if (context == null) return;
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE);
        String json = prefs.getString(KEY_CUSTOM_BLOCKLIST, null);
        Set<String> loaded = new LinkedHashSet<>();
        if (json != null && !json.isEmpty()) {
            try {
                JSONArray array = new JSONArray(json);
                for (int i = 0; i < array.length(); i++) {
                    String host = normalizeHost(array.optString(i, ""));
                    if (!host.isEmpty()) loaded.add(host);
                }
            } catch (JSONException ignored) {}
        }
        customBlockedHosts = Collections.unmodifiableSet(loaded);
    }

    public static List<String> getCustomHosts() {
        return new ArrayList<>(customBlockedHosts);
    }

    public static boolean addCustomHost(Context context, String rawInput) {
        String host = normalizeHost(rawInput);
        if (host.isEmpty() || !host.contains(".")) return false;
        Set<String> updated = new LinkedHashSet<>(customBlockedHosts);
        if (!updated.add(host)) return false;
        saveCustomHosts(context, updated);
        return true;
    }

    public static void removeCustomHost(Context context, String host) {
        if (host == null) return;
        Set<String> updated = new LinkedHashSet<>(customBlockedHosts);
        if (updated.remove(normalizeHost(host))) {
            saveCustomHosts(context, updated);
        }
    }

    /** Dùng cho unit test để nạp danh sách chặn tùy chỉnh trực tiếp trong bộ nhớ. */
    public static void setCustomHostsForTest(List<String> hosts) {
        Set<String> set = new LinkedHashSet<>();
        if (hosts != null) {
            for (String h : hosts) {
                String normalized = normalizeHost(h);
                if (!normalized.isEmpty()) set.add(normalized);
            }
        }
        customBlockedHosts = Collections.unmodifiableSet(set);
    }

    public static String normalizeHost(String raw) {
        if (raw == null) return "";
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return "";
        if (s.contains("://")) {
            try {
                String h = URI.create(s).getHost();
                if (h != null) s = h.toLowerCase(Locale.ROOT);
            } catch (Exception e) {
                return "";
            }
        } else {
            int slash = s.indexOf('/');
            if (slash >= 0) s = s.substring(0, slash);
        }
        while (s.endsWith(".")) {
            s = s.substring(0, s.length() - 1);
        }
        s = s.replaceFirst("^www\\.", "");
        return s.contains(" ") ? "" : s;
    }

    private static void saveCustomHosts(Context context, Set<String> hosts) {
        customBlockedHosts = Collections.unmodifiableSet(new LinkedHashSet<>(hosts));
        if (context == null) return;
        JSONArray array = new JSONArray();
        for (String h : hosts) {
            array.put(h);
        }
        context.getApplicationContext()
                .getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CUSTOM_BLOCKLIST, array.toString())
                .apply();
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
        for (String customHost : customBlockedHosts) {
            if (isSameOrSubdomain(host, customHost)) return true;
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
        List<String> combinedHosts = new ArrayList<>();
        Collections.addAll(combinedHosts, AD_HOSTS);
        combinedHosts.addAll(customBlockedHosts);
        String adHostsJs = toJsArray(combinedHosts.toArray(new String[0]));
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
                "  function hideAdsIn(root) {" +
                "    if (!root || !root.querySelectorAll) return;" +
                "    if (root.nodeType === 1) hideElement(root);" +
                "    var all = root.querySelectorAll('*');" +
                "    for (var i = 0; i < all.length; i++) hideElement(all[i]);" +
                "    var iframes = root.querySelectorAll('iframe');" +
                "    for (var m = 0; m < iframes.length; m++) {" +
                "      var src = iframes[m].src || '';" +
                "      if (src && isBlockedHost(src)) {" +
                "        iframes[m].style.setProperty('display', 'none', 'important');" +
                "      }" +
                "    }" +
                "  }" +
                "  function hideElement(el) {" +
                "    var tag = el.tagName ? el.tagName.toLowerCase() : '';" +
                "    if (tag === 'html' || tag === 'body' || tag === 'head' || tag === 'script' || tag === 'style') return;" +
                "    if (tag === 'iframe') {" +
                "      var isrc = el.src || '';" +
                "      if (isrc && isBlockedHost(isrc)) el.style.setProperty('display', 'none', 'important');" +
                "      return;" +
                "    }" +
                "    if (el.children && el.children.length > 6) return;" +
                "    var cls = (typeof el.className === 'string') ? el.className : '';" +
                "    if (hasAdToken(el.id) || hasAdToken(cls)) {" +
                "      el.style.setProperty('display', 'none', 'important');" +
                "    }" +
                "  }" +
                "  hideAdsIn(document);" +
                "  if (!window.__mcAdObserver && window.MutationObserver && document.documentElement) {" +
                "    var pendingNodes = [];" +
                "    var timer = null;" +
                "    var observer = new MutationObserver(function(mutations) {" +
                "      for (var i = 0; i < mutations.length; i++) {" +
                "        var added = mutations[i].addedNodes;" +
                "        for (var j = 0; j < added.length; j++) {" +
                "          if (added[j].nodeType === 1) pendingNodes.push(added[j]);" +
                "        }" +
                "      }" +
                "      if (!timer && pendingNodes.length > 0) {" +
                "        timer = setTimeout(function() {" +
                "          var batch = pendingNodes.slice(0, 120);" +
                "          pendingNodes = [];" +
                "          timer = null;" +
                "          for (var k = 0; k < batch.length; k++) hideAdsIn(batch[k]);" +
                "        }, 120);" +
                "      }" +
                "    });" +
                "    observer.observe(document.documentElement, { childList: true, subtree: true });" +
                "    window.__mcAdObserver = observer;" +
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
