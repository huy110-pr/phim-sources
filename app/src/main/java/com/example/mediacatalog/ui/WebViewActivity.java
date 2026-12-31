package com.example.mediacatalog.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PictureInPictureParams;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.util.Rational;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.example.mediacatalog.R;
import com.example.mediacatalog.data.ContinueWatchingHelper;
import com.example.mediacatalog.data.DatabaseHelper;
import com.example.mediacatalog.model.WebTab;
import com.example.mediacatalog.util.AdFilterUtil;
import com.example.mediacatalog.util.EdgeToEdgeHelper;
import com.example.mediacatalog.util.EpisodeParser;
import com.example.mediacatalog.util.SettingsManager;

import java.io.ByteArrayInputStream;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class WebViewActivity extends AppCompatActivity {

    private static final String MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 13; SM-G998B) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";
    private static final String DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    // ============ UI ============
    private WebView webView;
    private ImageButton btnBack;
    private ImageButton btnMore;
    private View bottomNavBar;
    private boolean isDesktopMode = false;
    private ProgressBar progressBar;
    private TextView tvTitle;
    private View toolbarLayout;
    private FrameLayout fullscreenContainer;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private int originalOrientation;
    private String currentUrl = "";
    private boolean pageFullyLoaded = false;

    private FixedSwipeRefreshLayout swipeRefreshLayout;
    private ImageButton btnNavBack, btnNavForward, btnReload, btnBookmarkToggle, btnShare;
    private View errorLayout;
    private TextView tvErrorMessage;
    private Button btnRetry;
    private boolean isPageLoading = false;

    private DatabaseHelper dbHelper;
    private ContinueWatchingHelper continueWatchingHelper;
    private String lastSavedContinueKey = "";

    // ============ TAB MANAGEMENT (WebView chỉ thuộc về Activity này) ============
    private FrameLayout webViewContainer;
    private View btnTabCounter;
    private TextView tvTabCount;
    private TabManager tabManager;
    private String currentTabId;
    private final Map<String, WebView> tabWebViews = new HashMap<>();
    private final Map<String, WebChromeClient> tabChromeClients = new HashMap<>();

    // ============ THEME ============
    private int lastKnownThemeMode;

    private final ActivityResultLauncher<Intent> tabListLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                pruneClosedTabWebViews();
                if (result.getResultCode() == Activity.RESULT_OK) {
                    Intent data = result.getData();
                    if (data != null && data.getBooleanExtra("open_new_tab", false)) {
                        openNewTab("https://www.google.com");
                        return;
                    }
                    String switchId = data != null ? data.getStringExtra("switch_to_tab_id") : null;
                    if (switchId != null) {
                        WebTab target = tabManager.getTabById(switchId);
                        if (target != null) {
                            showTab(target);
                        }
                    } else if (tabManager.getTabCount() == 0) {
                        finish();
                        return;
                    } else {
                        WebTab active = tabManager.getActiveTab();
                        if (active != null && !active.getId().equals(currentTabId)) {
                            showTab(active);
                        }
                    }
                } else if (tabManager.getTabCount() == 0) {
                    finish();
                    return;
                }
                updateTabCounter();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_webview);

        lastKnownThemeMode = new SettingsManager(this).getDarkMode();

        btnBack = findViewById(R.id.btnBack);
        btnMore = findViewById(R.id.btnMore);
        bottomNavBar = findViewById(R.id.bottomNavBar);
        progressBar = findViewById(R.id.progressBar);
        tvTitle = findViewById(R.id.tvTitle);
        toolbarLayout = findViewById(R.id.toolbarLayout);
        fullscreenContainer = findViewById(R.id.fullscreenContainer);
        swipeRefreshLayout = findViewById(R.id.swipeRefreshLayout);
        btnNavBack = findViewById(R.id.btnNavBack);
        btnNavForward = findViewById(R.id.btnNavForward);
        btnReload = findViewById(R.id.btnReload);
        btnBookmarkToggle = findViewById(R.id.btnBookmarkToggle);
        btnShare = findViewById(R.id.btnShare);
        errorLayout = findViewById(R.id.errorLayout);
        tvErrorMessage = findViewById(R.id.tvErrorMessage);
        btnRetry = findViewById(R.id.btnRetry);
        btnTabCounter = findViewById(R.id.btnTabCounter);
        tvTabCount = findViewById(R.id.tvTabCount);
        webViewContainer = findViewById(R.id.webViewContainer);
        EdgeToEdgeHelper.apply(this, toolbarLayout, bottomNavBar);

        dbHelper = new DatabaseHelper(this);
        continueWatchingHelper = new ContinueWatchingHelper(this);
        tabManager = TabManager.getInstance();

        String url = getIntent().getStringExtra("url");
        if (url == null) url = "";
        String initialTitle = getIntent().getStringExtra("title");

        WebTab tab = savedInstanceState != null
                ? tabManager.getActiveTab()
                : tabManager.findByOpenedUrl(url);
        if (tab == null) {
            tab = tabManager.createNewTab(url);
            if (initialTitle != null && !initialTitle.trim().isEmpty()) {
                tab.setTitle(initialTitle.trim());
            }
        }
        showTab(tab);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleBack();
            }
        });

        btnTabCounter.setOnClickListener(v ->
                tabListLauncher.launch(new Intent(WebViewActivity.this, TabListActivity.class)));

        btnMore.setOnClickListener(this::showMoreMenu);
        tvTitle.setOnClickListener(v -> showEditUrlDialog());

        btnBack.setOnClickListener(v -> finish());

        swipeRefreshLayout.setOnRefreshListener(() -> {
            if (webView == null || webView.canScrollVertically(-1)) {
                swipeRefreshLayout.setRefreshing(false);
            } else {
                webView.reload();
            }
        });
        swipeRefreshLayout.setDistanceToTriggerSync(
                (int) (80 * getResources().getDisplayMetrics().density));

        btnNavBack.setOnClickListener(v -> {
            if (webView != null && webView.canGoBack()) webView.goBack();
        });

        btnNavForward.setOnClickListener(v -> {
            if (webView != null && webView.canGoForward()) webView.goForward();
        });

        btnReload.setOnClickListener(v -> {
            if (webView == null) return;
            if (isPageLoading) webView.stopLoading();
            else webView.reload();
        });

        btnBookmarkToggle.setOnClickListener(v -> toggleBookmark());

        btnShare.setOnClickListener(v -> {
            if (!currentUrl.isEmpty()) {
                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                shareIntent.setType("text/plain");
                shareIntent.putExtra(Intent.EXTRA_TEXT, currentUrl);
                openSafely(Intent.createChooser(shareIntent, "Chia sẻ link"));
            }
        });

        btnRetry.setOnClickListener(v -> {
            if (webView == null || currentUrl.isEmpty()) return;
            errorLayout.setVisibility(View.GONE);
            swipeRefreshLayout.setVisibility(View.VISIBLE);
            webView.loadUrl(currentUrl);
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String url = intent.getStringExtra("url");
        if (url == null || url.isEmpty()) return;
        String initialTitle = intent.getStringExtra("title");

        WebTab existing = tabManager.findByOpenedUrl(url);
        if (existing != null) {
            showTab(existing);
        } else {
            WebTab newTab = tabManager.createNewTab(url);
            if (initialTitle != null && !initialTitle.trim().isEmpty()) {
                newTab.setTitle(initialTitle.trim());
            }
            showTab(newTab);
        }
    }

    @Override
    protected void onPause() {
        if (webView != null) {
            webView.onPause();
            webView.pauseTimers();
        }
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) {
            webView.resumeTimers();
            webView.onResume();
        }
        updateTabCounter();
        int currentMode = new SettingsManager(this).getDarkMode();
        if (currentMode != lastKnownThemeMode) {
            lastKnownThemeMode = currentMode;
            recreate();
        }
    }

    // ============================================================
    // QUẢN LÝ TAB & VÒNG ĐỜI WEBVIEW
    // ============================================================
    private void showTab(WebTab tab) {
        if (tab == null) return;

        // Tạm dừng và gỡ WebView cũ trước khi gắn WebView mới
        if (webView != null) {
            webView.onPause();
            if (webView.getParent() instanceof ViewGroup) {
                ((ViewGroup) webView.getParent()).removeView(webView);
            }
        }

        WebView target = tabWebViews.get(tab.getId());
        if (target == null) {
            target = createWebViewForTab(tab);
        }

        if (target.getParent() instanceof ViewGroup) {
            ((ViewGroup) target.getParent()).removeView(target);
        }
        webViewContainer.addView(target, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        webView = target;
        swipeRefreshLayout.setTargetWebView(webView);
        currentTabId = tab.getId();
        tabManager.setActiveTab(currentTabId);
        currentUrl = tab.getUrl();
        lastSavedContinueKey = "";
        isPageLoading = false;
        btnReload.setImageResource(R.drawable.ic_refresh);
        errorLayout.setVisibility(View.GONE);
        swipeRefreshLayout.setVisibility(View.VISIBLE);
        swipeRefreshLayout.setRefreshing(false);
        tvTitle.setText(tab.getTitle());

        webView.resumeTimers();
        webView.onResume();

        updateBookmarkIcon();
        updateNavButtons();
        updateTabCounter();
    }

    private WebView createWebViewForTab(WebTab tab) {
        WebView wv = new WebView(this);
        configureWebSettings(wv);
        WebChromeClient chromeClient = setupWebViewClients(wv, tab.getId());
        tabWebViews.put(tab.getId(), wv);
        tabChromeClients.put(tab.getId(), chromeClient);

        Bundle savedState = tab.getSavedState();
        if (savedState != null) {
            wv.restoreState(savedState);
            tab.setSavedState(null);
        } else if (!tab.getUrl().isEmpty()) {
            wv.loadUrl(tab.getUrl());
        }
        return wv;
    }

    private void openNewTab(String url) {
        WebTab newTab = tabManager.createNewTab(url);
        showTab(newTab);
    }

    private void destroyWebView(WebView wv) {
        if (wv == null) return;
        if (wv.getParent() instanceof ViewGroup) {
            ((ViewGroup) wv.getParent()).removeView(wv);
        }
        wv.stopLoading();
        wv.onPause();
        wv.setWebChromeClient(null);
        wv.setWebViewClient(new WebViewClient());
        wv.loadUrl("about:blank");
        wv.clearHistory();
        wv.removeAllViews();
        wv.destroy();
    }

    private void pruneClosedTabWebViews() {
        Set<String> aliveIds = tabManager.getAllTabIds();
        List<String> staleIds = new ArrayList<>();
        for (String id : tabWebViews.keySet()) {
            if (!aliveIds.contains(id)) {
                staleIds.add(id);
            }
        }
        for (String id : staleIds) {
            WebView stale = tabWebViews.remove(id);
            tabChromeClients.remove(id);
            if (stale == webView) {
                webView = null;
                swipeRefreshLayout.setTargetWebView(null);
                currentTabId = null;
            }
            destroyWebView(stale);
        }
    }

    private void handleBack() {
        if (customView != null) {
            WebChromeClient client = tabChromeClients.get(currentTabId);
            if (client != null) {
                client.onHideCustomView();
            }
            return;
        }
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        if (tabManager.getTabCount() > 1) {
            String closingId = currentTabId;
            WebView closingWv = tabWebViews.remove(closingId);
            tabChromeClients.remove(closingId);
            webView = null;
            swipeRefreshLayout.setTargetWebView(null);
            currentTabId = null;
            tabManager.closeTab(closingId);
            destroyWebView(closingWv);

            WebTab active = tabManager.getActiveTab();
            if (active != null) {
                showTab(active);
            } else {
                finish();
            }
        } else {
            tabManager.closeAllTabs();
            finish();
        }
    }

    // ============================================================
    // CẤU HÌNH WEBVIEW (AN TOÀN)
    // ============================================================
    private void configureWebSettings(WebView wv) {
        WebSettings settings = wv.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setBuiltInZoomControls(false);
        settings.setSupportZoom(false);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setUserAgentString(isDesktopMode ? DESKTOP_UA : MOBILE_UA);
        settings.setSupportMultipleWindows(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);

        wv.setLayerType(View.LAYER_TYPE_NONE, null);
        wv.setBackgroundColor(0xFFFFFFFF);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(wv, true);
    }

    // ============================================================
    // GẮN CLIENT CHO WEBVIEW
    // ============================================================
    private WebChromeClient setupWebViewClients(WebView wv, String tabId) {
        wv.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                if (isBlocked(url)) return true;

                String scheme = request.getUrl().getScheme();
                if (scheme != null && !scheme.matches("(?i)https?|about|data|blob")) {
                    // Chỉ mở app ngoài khi người dùng bấm hoặc redirect, tránh quảng cáo tự bật app
                    if (request.hasGesture() || request.isRedirect()) {
                        openAppLink(view, url);
                    }
                    return true;
                }
                if (isVideoUrl(url)) {
                    openVideoExternally(url);
                    return true;
                }
                if (pageFullyLoaded && !request.hasGesture() && isDifferentHost(currentUrl, url)) {
                    return true;
                }
                if (request.hasGesture() && view == webView) {
                    currentUrl = url;
                }
                return false;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                if (view != webView) return;
                progressBar.setVisibility(View.VISIBLE);
                pageFullyLoaded = false;
                isPageLoading = true;
                btnReload.setImageResource(R.drawable.ic_close);
                errorLayout.setVisibility(View.GONE);
                swipeRefreshLayout.setVisibility(View.VISIBLE);
                view.setVisibility(View.VISIBLE);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                String title = view.getTitle();
                tabManager.updateTabInfo(tabId, url, title);

                if (view != webView) return;
                progressBar.setVisibility(View.GONE);
                view.setVisibility(View.VISIBLE);
                pageFullyLoaded = true;
                isPageLoading = false;
                btnReload.setImageResource(R.drawable.ic_refresh);
                swipeRefreshLayout.setRefreshing(false);
                currentUrl = url;

                if (title != null && !title.isEmpty()) {
                    tvTitle.setText(title);
                    trackContinueWatching(title, url);
                }

                updateBookmarkIcon();
                updateNavButtons();
                injectAdBlockScript(view);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (view != webView) return;
                if (request.isForMainFrame()) {
                    String scheme = request.getUrl().getScheme();
                    if (scheme != null && !scheme.matches("(?i)https?")) {
                        return;
                    }
                    showErrorPage("Không thể tải trang. Vui lòng kiểm tra kết nối mạng.");
                }
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                if (isBlocked(url)) {
                    return new WebResourceResponse("text/plain", "utf-8",
                            new ByteArrayInputStream(new byte[0]));
                }
                return null;
            }
        });

        WebChromeClient chromeClient = new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (view != webView) return;
                if (newProgress < 100) {
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setProgress(newProgress);
                } else {
                    progressBar.setVisibility(View.GONE);
                }
            }

            @Override
            public void onReceivedTitle(WebView view, String title) {
                if (title != null && !title.isEmpty()) {
                    tabManager.updateTabInfo(tabId, null, title);
                    if (view == webView) {
                        tvTitle.setText(title);
                        if (view.getUrl() != null) {
                            trackContinueWatching(title, view.getUrl());
                        }
                    }
                }
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog,
                                          boolean isUserGesture, android.os.Message resultMsg) {
                return false;
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) {
                    if (callback != null) callback.onCustomViewHidden();
                    return;
                }
                customView = view;
                customViewCallback = callback;
                originalOrientation = getRequestedOrientation();
                if (webView != null) webView.setVisibility(View.GONE);
                toolbarLayout.setVisibility(View.GONE);
                fullscreenContainer.addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
                fullscreenContainer.setVisibility(View.VISIBLE);
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                hideSystemUI();
            }

            @Override
            public void onHideCustomView() {
                if (customView == null) return;
                if (webView != null) webView.setVisibility(View.VISIBLE);
                toolbarLayout.setVisibility(View.VISIBLE);
                fullscreenContainer.setVisibility(View.GONE);
                fullscreenContainer.removeView(customView);
                customView = null;
                if (customViewCallback != null) {
                    customViewCallback.onCustomViewHidden();
                    customViewCallback = null;
                }
                setRequestedOrientation(originalOrientation);
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                showSystemUI();
            }
        };
        wv.setWebChromeClient(chromeClient);

        wv.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) -> {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            openSafely(intent);
        });

        return chromeClient;
    }

    private boolean openSafely(Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "Không có ứng dụng để mở liên kết này", Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    /** Xử lý intent://, market://, tel:, mailto:... mà không hiện trang lỗi. */
    private void openAppLink(WebView view, String url) {
        try {
            Intent intent = url.startsWith("intent:")
                    ? Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                    : new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            String scheme = intent.getScheme();
            if ("file".equalsIgnoreCase(scheme) || "content".equalsIgnoreCase(scheme)) return;

            intent.addCategory(Intent.CATEGORY_BROWSABLE);
            intent.setComponent(null);
            intent.setSelector(null);
            String fallback = intent.getStringExtra("browser_fallback_url");
            if (!openSafely(intent) && fallback != null && fallback.startsWith("https://")) {
                view.loadUrl(fallback);
            }
        } catch (URISyntaxException e) {
            Toast.makeText(this, "Liên kết không hợp lệ", Toast.LENGTH_SHORT).show();
        }
    }

    // ============================================================
    // SAVE CONTINUE WATCHING
    // ============================================================
    private void trackContinueWatching(String title, String url) {
        if (title == null || title.isEmpty() || url == null || url.isEmpty()) return;
        if (EpisodeParser.isLikelyHomePage(title)) return;

        String episode = EpisodeParser.extractEpisode(title);
        String key = url + "|" + episode;
        if (key.equals(lastSavedContinueKey)) return;

        String movieTitle = EpisodeParser.extractMovieTitle(title);
        continueWatchingHelper.save(movieTitle, url, episode);
        lastSavedContinueKey = key;
    }

    private void updateTabCounter() {
        if (tvTabCount != null && tabManager != null) {
            tvTabCount.setText(String.valueOf(tabManager.getTabCount()));
        }
    }

    // ============================================================
    // BOOKMARK & UI
    // ============================================================
    private void toggleBookmark() {
        if (currentUrl.isEmpty() || webView == null) return;
        if (dbHelper.isBookmarked(currentUrl)) {
            dbHelper.deleteBookmarkByLink(currentUrl);
            btnBookmarkToggle.setImageResource(R.drawable.ic_star_border);
            Toast.makeText(this, "Đã bỏ lưu trang", Toast.LENGTH_SHORT).show();
        } else {
            String title = webView.getTitle();
            if (title == null || title.isEmpty()) title = currentUrl;
            dbHelper.addBookmark(title, currentUrl);
            btnBookmarkToggle.setImageResource(R.drawable.ic_star_filled);
            Toast.makeText(this, "Đã lưu trang - xem lại trong Bookmark", Toast.LENGTH_SHORT).show();
        }
    }

    private void updateBookmarkIcon() {
        if (!currentUrl.isEmpty() && dbHelper.isBookmarked(currentUrl)) {
            btnBookmarkToggle.setImageResource(R.drawable.ic_star_filled);
        } else {
            btnBookmarkToggle.setImageResource(R.drawable.ic_star_border);
        }
    }

    private void updateNavButtons() {
        boolean canBack = webView != null && webView.canGoBack();
        boolean canForward = webView != null && webView.canGoForward();
        btnNavBack.setAlpha(canBack ? 1f : 0.35f);
        btnNavForward.setAlpha(canForward ? 1f : 0.35f);
    }

    private void showErrorPage(String message) {
        progressBar.setVisibility(View.GONE);
        swipeRefreshLayout.setRefreshing(false);
        isPageLoading = false;
        btnReload.setImageResource(R.drawable.ic_refresh);
        tvErrorMessage.setText(message);
        errorLayout.setVisibility(View.VISIBLE);
        swipeRefreshLayout.setVisibility(View.GONE);
    }

    // ============================================================
    // KIỂM TRA CHẶN & MỞ VIDEO
    // ============================================================
    private boolean isBlocked(String url) {
        return AdFilterUtil.isAdDomain(url);
    }

    private boolean isDifferentHost(String fromUrl, String toUrl) {
        try {
            String fromHost = Uri.parse(fromUrl).getHost();
            String toHost = Uri.parse(toUrl).getHost();
            if (fromHost == null || toHost == null) return false;
            fromHost = fromHost.replaceFirst("^www\\.", "");
            toHost = toHost.replaceFirst("^www\\.", "");
            return !fromHost.equalsIgnoreCase(toHost);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isVideoUrl(String url) {
        if (url == null || url.isEmpty()) return false;
        String lowerUrl = url.toLowerCase(Locale.ROOT);
        return lowerUrl.endsWith(".mp4") || lowerUrl.endsWith(".m3u8") ||
                lowerUrl.endsWith(".ts") || lowerUrl.endsWith(".avi") ||
                lowerUrl.endsWith(".mkv") || lowerUrl.endsWith(".webm") ||
                lowerUrl.contains(".m3u8?") || lowerUrl.contains("playlist.m3u8") ||
                lowerUrl.contains("master.m3u8");
    }

    private void openVideoExternally(String url) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        openSafely(intent);
    }

    private void injectAdBlockScript(WebView view) {
        view.evaluateJavascript(AdFilterUtil.buildWebViewAdBlockScript(), null);
    }

    private void showMoreMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        Menu menu = popup.getMenu();
        menu.add(0, 1, 0, "Mở bằng trình duyệt ngoài");
        menu.add(0, 2, 1, "Sao chép link");
        menu.add(0, 3, 2, "Chế độ máy tính").setCheckable(true).setChecked(isDesktopMode);
        menu.add(0, 4, 3, "Nhập link khác");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            menu.add(0, 5, 4, "Thu nhỏ (PiP)");
        }

        popup.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1:
                    if (!currentUrl.isEmpty()) {
                        openSafely(new Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)));
                    }
                    return true;
                case 2:
                    copyCurrentUrl();
                    return true;
                case 3:
                    toggleDesktopMode();
                    return true;
                case 4:
                    showEditUrlDialog();
                    return true;
                case 5:
                    enterPipMode();
                    return true;
                default:
                    return false;
            }
        });
        popup.show();
    }

    private void copyCurrentUrl() {
        if (currentUrl.isEmpty()) return;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("url", currentUrl));
            Toast.makeText(this, "Đã sao chép link", Toast.LENGTH_SHORT).show();
        }
    }

    private void toggleDesktopMode() {
        isDesktopMode = !isDesktopMode;
        if (webView != null) {
            webView.getSettings().setUserAgentString(isDesktopMode ? DESKTOP_UA : MOBILE_UA);
            webView.getSettings().setSupportZoom(isDesktopMode);
            webView.getSettings().setBuiltInZoomControls(isDesktopMode);
            webView.getSettings().setDisplayZoomControls(false);
            webView.reload();
        }
        Toast.makeText(this,
                isDesktopMode ? "Đã bật chế độ máy tính" : "Đã về chế độ điện thoại",
                Toast.LENGTH_SHORT).show();
    }

    private void showEditUrlDialog() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint("https://...");
        input.setText(currentUrl);
        input.setSelectAllOnFocus(true);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        FrameLayout container = new FrameLayout(this);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(input);

        new AlertDialog.Builder(this)
                .setTitle("Mở link")
                .setView(container)
                .setPositiveButton("Đi tới", (d, w) -> {
                    String raw = input.getText().toString().trim();
                    if (raw.isEmpty()) return;
                    String lower = raw.toLowerCase(Locale.ROOT);
                    if (lower.startsWith("http://")) {
                        Toast.makeText(this, "Chỉ hỗ trợ liên kết HTTPS", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!lower.startsWith("https://")) {
                        raw = "https://" + raw;
                    }
                    currentUrl = raw;
                    if (webView != null) {
                        errorLayout.setVisibility(View.GONE);
                        swipeRefreshLayout.setVisibility(View.VISIBLE);
                        webView.loadUrl(raw);
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void enterPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                PictureInPictureParams params = new PictureInPictureParams.Builder()
                        .setAspectRatio(new Rational(16, 9))
                        .build();
                enterPictureInPictureMode(params);
            } catch (Exception e) {
                Toast.makeText(this, "Thiết bị không hỗ trợ PiP", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
        int visibility = isInPictureInPictureMode ? View.GONE : View.VISIBLE;
        if (toolbarLayout != null) toolbarLayout.setVisibility(customView != null ? View.GONE : visibility);
        if (bottomNavBar != null) bottomNavBar.setVisibility(visibility);
    }

    private void hideSystemUI() {
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        controller.hide(WindowInsetsCompat.Type.systemBars());
    }

    private void showSystemUI() {
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.show(WindowInsetsCompat.Type.systemBars());
    }

    @Override
    protected void onDestroy() {
        if (swipeRefreshLayout != null) {
            swipeRefreshLayout.setTargetWebView(null);
        }
        if (tabManager != null) {
            if (isFinishing()) {
                // Đóng hẳn Activity -> dọn sạch metadata tab để lần mở sau không giữ tab rỗng mất history
                tabManager.closeAllTabs();
            } else {
                for (Map.Entry<String, WebView> entry : tabWebViews.entrySet()) {
                    String id = entry.getKey();
                    WebView wv = entry.getValue();
                    if (wv != null && tabManager.getTabById(id) != null) {
                        tabManager.updateTabInfo(id, wv.getUrl(), wv.getTitle());
                        Bundle state = new Bundle();
                        wv.saveState(state);
                        tabManager.saveTabState(id, state);
                    }
                }
            }
        }
        for (WebView wv : tabWebViews.values()) {
            destroyWebView(wv);
        }
        tabWebViews.clear();
        tabChromeClients.clear();
        webView = null;
        customView = null;
        customViewCallback = null;
        if (dbHelper != null) dbHelper.close();
        if (continueWatchingHelper != null) continueWatchingHelper.close();
        super.onDestroy();
    }
}
