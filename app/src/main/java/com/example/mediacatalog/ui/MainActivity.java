package com.example.mediacatalog.ui;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.mediacatalog.R;
import com.example.mediacatalog.data.ContinueWatchingHelper;
import com.example.mediacatalog.data.DatabaseHelper;
import com.example.mediacatalog.data.SourceModel;
import com.example.mediacatalog.data.SourceRepository;
import com.example.mediacatalog.network.ApiService;
import com.example.mediacatalog.util.AdFilterUtil;
import com.example.mediacatalog.util.CacheManager;
import com.example.mediacatalog.util.EdgeToEdgeHelper;
import com.example.mediacatalog.util.SettingsManager;
import com.example.mediacatalog.worker.UpdateCheckWorker;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.tabs.TabLayout;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.UnknownServiceException;
import java.security.cert.CertPathValidatorException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLException;

import okhttp3.OkHttpClient;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;

public class MainActivity extends AppCompatActivity {

    // ============ UI ============
    private AutoCompleteTextView edtUrl;
    private EditText edtSearch;
    private ImageButton btnFetch;
    private ImageButton btnSearch;
    private Button btnBookmarks;
    private Button btnAutoUpdate;
    private ListView listView;
    private TabLayout tabLayout;
    private View loadingLayout;
    private View emptyLayout;
    private TextView tvEmptyMessage;
    private Button btnOpenInBrowser;
    private View scrollQuickSources;
    private ChipGroup chipGroupQuickSources;
    private String lastFailedUrl = "";

    // ============ CONTINUE WATCHING ============
    private ContinueWatchingHelper continueWatchingHelper;
    private ContinueWatchingAdapter continueAdapter;
    private RecyclerView recyclerContinueWatching;
    private View sectionContinueWatching;
    private TextView tvClearContinueWatching;

    // ============ DATA ============
    private ApiService apiService;
    private DatabaseHelper dbHelper;
    private CacheManager cacheManager;
    private List<String> linkList = new ArrayList<>();
    private List<String> fullLinkList = new ArrayList<>();
    private List<String> fullTitleList = new ArrayList<>();
    private List<String> fetchedLinkList = new ArrayList<>();
    private List<String> fetchedTitleList = new ArrayList<>();
    private boolean showingBookmarks = false;
    private List<SourceModel> renderedQuickSources = new ArrayList<>();
    private Call<ResponseBody> currentFetchCall;
    private final Set<String> bookmarkedLinks = new HashSet<>();
    private BookmarkAdapter currentListAdapter;
    private final ExecutorService parseExecutor = Executors.newSingleThreadExecutor();

    // ============ THEME ============
    private int lastKnownThemeMode;

    // ============ LỊCH SỬ LINK ============
    private static final String PREFS_NAME = "media_catalog_prefs";
    private static final String KEY_URL_HISTORY = "url_history";
    private static final int MAX_HISTORY = 20;
    private List<String> urlHistoryList = new ArrayList<>();
    private ArrayAdapter<String> urlHistoryAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        EdgeToEdgeHelper.apply(this, findViewById(R.id.appBarLayout));

        // Ghi nhớ theme
        lastKnownThemeMode = new SettingsManager(this).getDarkMode();

        // ============ Ánh xạ view ============
        edtUrl = findViewById(R.id.edtUrl);
        edtSearch = findViewById(R.id.edtSearch);
        btnFetch = findViewById(R.id.btnFetch);
        btnSearch = findViewById(R.id.btnSearch);
        btnBookmarks = findViewById(R.id.btnBookmarks);
        btnAutoUpdate = findViewById(R.id.btnAutoUpdate);
        listView = findViewById(R.id.listView);
        tabLayout = findViewById(R.id.tabLayout);
        loadingLayout = findViewById(R.id.loadingLayout);
        emptyLayout = findViewById(R.id.emptyLayout);
        tvEmptyMessage = findViewById(R.id.tvEmptyMessage);
        btnOpenInBrowser = findViewById(R.id.btnOpenInBrowser);
        scrollQuickSources = findViewById(R.id.scrollQuickSources);
        chipGroupQuickSources = findViewById(R.id.chipGroupQuickSources);
        btnOpenInBrowser.setOnClickListener(v -> {
            if (!lastFailedUrl.isEmpty()) {
                openInWebView(lastFailedUrl);
            }
        });

        // Continue Watching
        sectionContinueWatching = findViewById(R.id.sectionContinueWatching);
        recyclerContinueWatching = findViewById(R.id.recyclerContinueWatching);
        tvClearContinueWatching = findViewById(R.id.tvClearContinueWatching);

        dbHelper = new DatabaseHelper(this);
        cacheManager = new CacheManager(this);
        continueWatchingHelper = new ContinueWatchingHelper(this);

        // ============ Nút Cài đặt + Kho phim ============
        findViewById(R.id.btnSettings).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, SettingsActivity.class)));

        findViewById(R.id.btnSources).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, SourceListActivity.class)));

        // ============ Continue Watching RecyclerView ============
        recyclerContinueWatching.setLayoutManager(
                new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));

        continueAdapter = new ContinueWatchingAdapter(new ContinueWatchingAdapter.Listener() {
            @Override
            public void onClick(ContinueWatchingHelper.Item item) {
                Intent intent = new Intent(MainActivity.this, WebViewActivity.class);
                intent.putExtra("url", item.link);
                intent.putExtra("title", item.title);
                startActivity(intent);
            }

            @Override
            public void onRemove(ContinueWatchingHelper.Item item) {
                continueWatchingHelper.delete(item.id);
                loadContinueWatching();
                Toast.makeText(MainActivity.this,
                        "Đã xóa khỏi danh sách", Toast.LENGTH_SHORT).show();
            }
        });
        recyclerContinueWatching.setAdapter(continueAdapter);

        tvClearContinueWatching.setOnClickListener(v -> {
            new android.app.AlertDialog.Builder(MainActivity.this)
                    .setTitle("Xóa danh sách xem dở")
                    .setMessage("Xóa toàn bộ phim trong danh sách đang xem dở?")
                    .setPositiveButton("Xóa", (d, w) -> {
                        continueWatchingHelper.clearAll();
                        loadContinueWatching();
                        Toast.makeText(MainActivity.this,
                                "Đã xóa tất cả", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("Hủy", null)
                    .show();
        });

        // ============ Lịch sử link ============
        loadUrlHistory();
        urlHistoryAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                urlHistoryList
        );
        edtUrl.setAdapter(urlHistoryAdapter);
        edtUrl.setThreshold(1);

        edtUrl.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                edtUrl.post(() -> {
                    if (!isFinishing() && !isDestroyed() && edtUrl.isAttachedToWindow()) {
                        try {
                            edtUrl.showDropDown();
                        } catch (Exception ignored) {}
                    }
                });
            }
        });

        // ============ Xin quyền thông báo ============
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(
                        new String[]{Manifest.permission.POST_NOTIFICATIONS}, 100);
            }
        }

        // ============ Retrofit ============
        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .addInterceptor(chain -> {
                    okhttp3.Request original = chain.request();
                    okhttp3.Request request = original.newBuilder()
                            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
                                    "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                            .header("Accept-Language", "vi-VN,vi;q=0.9,en-US;q=0.8,en;q=0.7")
                            .build();
                    return chain.proceed(request);
                })
                .build();

        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl("https://example.com/")
                .client(client)
                .build();

        apiService = retrofit.create(ApiService.class);

        // ============ Tab ============
        tabLayout.addTab(tabLayout.newTab().setText("Phim"));
        tabLayout.addTab(tabLayout.newTab().setText("Anime"));
        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                switch (tab.getPosition()) {
                    case 0:
                        edtUrl.setHint("Nhập link trang phim (vd: phimmoi.net)");
                        break;
                    case 1:
                        edtUrl.setHint("Nhập link trang anime (vd: animehay.tv)");
                        break;
                }
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });

        // ============ Nút Lấy dữ liệu ============
        btnFetch.setOnClickListener(v -> {
            String url = edtUrl.getText().toString().trim();
            if (url.isEmpty()) {
                Toast.makeText(this, "Vui lòng nhập link", Toast.LENGTH_SHORT).show();
                return;
            }
            hideKeyboard(edtUrl);
            url = normalizeUrl(url);
            edtUrl.setText(url);
            addToUrlHistory(url);
            fetchData(url);
        });

        edtUrl.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO
                    || actionId == EditorInfo.IME_ACTION_DONE) {
                btnFetch.performClick();
                return true;
            }
            return false;
        });

        // ============ Nút Tìm kiếm + lọc tức thời (TextWatcher) ============
        btnSearch.setOnClickListener(v -> {
            String keyword = edtSearch.getText().toString().trim();
            hideKeyboard(edtSearch);
            if (keyword.isEmpty()) {
                restoreActiveList();
                return;
            }
            searchInList(keyword, true);
        });

        edtSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                if (fullTitleList.isEmpty()) return;
                String keyword = s != null ? s.toString().trim() : "";
                if (keyword.isEmpty()) {
                    restoreActiveList();
                } else {
                    searchInList(keyword, false);
                }
            }
        });

        edtSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH
                    || actionId == EditorInfo.IME_ACTION_DONE) {
                btnSearch.performClick();
                return true;
            }
            return false;
        });

        // ============ Nút Bookmark (chuyển đổi giữa Đã lưu và Kết quả fetch) ============
        btnBookmarks.setOnClickListener(v -> {
            if (showingBookmarks && !fetchedLinkList.isEmpty()) {
                showFetchedResults();
            } else {
                showBookmarks();
            }
        });

        // ============ Nút Auto Update (WorkManager) ============
        btnAutoUpdate.setOnClickListener(v -> {
            if (cacheManager.shouldCheckUpdate()) {
                UpdateCheckWorker.enqueueOneTime(MainActivity.this);
                Toast.makeText(this, "Đang kiểm tra phim mới...", Toast.LENGTH_SHORT).show();
            } else {
                new android.app.AlertDialog.Builder(this)
                        .setTitle("Đã kiểm tra gần đây")
                        .setMessage("Bạn đã kiểm tra phim mới trong vòng 6 giờ qua.\n\n" +
                                "Vẫn muốn kiểm tra lại?")
                        .setPositiveButton("Kiểm tra lại", (d, w) -> {
                            UpdateCheckWorker.enqueueOneTime(MainActivity.this);
                            Toast.makeText(this, "Đang kiểm tra...", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Hủy", null)
                        .show();
            }
        });

        // ============ Click mở link ============
        listView.setOnItemClickListener((parent, view, position, id) -> {
            String selectedLink = linkList.get(position);
            if (!selectedLink.isEmpty()) {
                openInWebView(selectedLink);
            } else {
                Toast.makeText(this, "Không có link để mở",
                        Toast.LENGTH_SHORT).show();
            }
        });

        // Load continue watching, bookmark cache & nguồn nhanh lần đầu
        refreshBookmarkCache();
        loadContinueWatching();
        loadQuickSources();
    }

    private void loadQuickSources() {
        SourceRepository.getInstance().loadSources(this, new SourceRepository.OnSourcesLoadedListener() {
            @Override
            public void onSuccess(List<SourceModel> sources) {
                if (isFinishing() || isDestroyed()) return;
                renderQuickSources(sources);
            }

            @Override
            public void onError(String error) {
                if (scrollQuickSources != null) {
                    scrollQuickSources.setVisibility(View.GONE);
                }
            }
        });
    }

    private void renderQuickSources(List<SourceModel> sources) {
        if (sources == null || sources.isEmpty()) {
            scrollQuickSources.setVisibility(View.GONE);
            renderedQuickSources = new ArrayList<>();
            return;
        }
        if (sameSources(renderedQuickSources, sources)) return;
        renderedQuickSources = new ArrayList<>(sources);
        chipGroupQuickSources.removeAllViews();
        int limit = Math.min(sources.size(), 10);
        for (int i = 0; i < limit; i++) {
            SourceModel source = sources.get(i);
            String label = (source.getIcon() != null && !source.getIcon().isEmpty()
                    ? source.getIcon() + " " : "") + source.getName();
            Chip chip = new Chip(MainActivity.this);
            chip.setText(label);
            chip.setCheckable(false);
            chip.setClickable(true);
            chip.setChipCornerRadius(12f * getResources().getDisplayMetrics().density);
            chip.setChipBackgroundColorResource(R.color.card_surface);
            chip.setChipStrokeColorResource(R.color.stroke_subtle);
            chip.setChipStrokeWidth(1f * getResources().getDisplayMetrics().density);
            chip.setTextColor(getColor(R.color.text_primary));
            chip.setTextSize(13f);
            chip.setOnClickListener(v -> openInWebView(source.getUrl()));
            chipGroupQuickSources.addView(chip);
        }
        scrollQuickSources.setVisibility(View.VISIBLE);
    }

    private boolean sameSources(List<SourceModel> a, List<SourceModel> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            String urlA = a.get(i).getUrl();
            String urlB = b.get(i).getUrl();
            String nameA = a.get(i).getName();
            String nameB = b.get(i).getName();
            if (urlA == null ? urlB != null : !urlA.equals(urlB)) return false;
            if (nameA == null ? nameB != null : !nameA.equals(nameB)) return false;
        }
        return true;
    }

    private void hideKeyboard(View view) {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && view != null) {
            imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
    }

    // ============================================================
    // onResume
    // ============================================================
    @Override
    protected void onResume() {
        super.onResume();

        refreshBookmarkCache();
        if (currentListAdapter != null) {
            currentListAdapter.notifyDataSetChanged();
        }

        // Đồng bộ lại chip nguồn nhanh nếu người dùng vừa làm mới bên SourceListActivity
        List<SourceModel> cachedSources = SourceRepository.getInstance().getSourceList();
        if (!cachedSources.isEmpty()) {
            renderQuickSources(cachedSources);
        }

        // Reload continue watching
        if (continueWatchingHelper != null) {
            loadContinueWatching();
        }

        // Check theme change
        int currentMode = new SettingsManager(this).getDarkMode();
        if (currentMode != lastKnownThemeMode) {
            lastKnownThemeMode = currentMode;
            recreate();
        }
    }

    // ============================================================
    // CONTINUE WATCHING
    // ============================================================
    private void loadContinueWatching() {
        List<ContinueWatchingHelper.Item> items = continueWatchingHelper.getAll();
        if (items.isEmpty()) {
            sectionContinueWatching.setVisibility(View.GONE);
        } else {
            sectionContinueWatching.setVisibility(View.VISIBLE);
            continueAdapter.updateData(items);
        }
    }

    // ============================================================
    // MỞ WEBVIEW
    // ============================================================
    private void openInWebView(String url) {
        Intent intent = new Intent(MainActivity.this, WebViewActivity.class);
        intent.putExtra("url", url);
        startActivity(intent);
    }

    // ============================================================
    // CHUẨN HÓA URL
    // ============================================================
    private String normalizeUrl(String url) {
        String u = url.trim();
        if (!u.toLowerCase(Locale.ROOT).startsWith("http://") &&
                !u.toLowerCase(Locale.ROOT).startsWith("https://")) {
            u = "https://" + u;
        }
        return u;
    }

    // ============================================================
    // LẤY DỮ LIỆU
    // ============================================================
    private void fetchData(String url) {
        if (currentFetchCall != null) {
            currentFetchCall.cancel();
            currentFetchCall = null;
        }
        btnFetch.setEnabled(false);
        showLoading();

        Call<ResponseBody> call;
        try {
            call = apiService.getHtml(url);
        } catch (IllegalArgumentException e) {
            btnFetch.setEnabled(true);
            showEmpty("Link không hợp lệ: " + e.getMessage());
            return;
        }

        currentFetchCall = call;
        call.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(@NonNull Call<ResponseBody> call,
                                   @NonNull Response<ResponseBody> response) {
                if (call.isCanceled() || call != currentFetchCall) return;
                currentFetchCall = null;
                if (!response.isSuccessful() || response.body() == null) {
                    btnFetch.setEnabled(true);
                    showEmpty("Lỗi server: " + response.code());
                    return;
                }

                // Đọc và parse HTML trên luồng nền để không giật UI
                final ResponseBody body = response.body();
                parseExecutor.execute(() -> {
                    List<String> displayList = new ArrayList<>();
                    List<String> parsedLinks = new ArrayList<>();
                    int adBlocked = 0;
                    String errorMsg = null;

                    try (ResponseBody b = body) {
                        String html = b.string();
                        Document doc = Jsoup.parse(html, url);

                        Elements adElements = doc.select(
                                ".ad, .ads, .adsbygoogle, .advertisement, .sponsored, " +
                                        ".ad-banner, .ad-container, .ads-banner, .banner-ads, .popup-ads, " +
                                        "#ad, #ads, [id^=ad-], [id^=ads-]");
                        for (Element ad : adElements) {
                            if (!ad.tagName().equals("html") && !ad.tagName().equals("body")) {
                                ad.remove();
                            }
                        }

                        Elements items = doc.select("a");
                        for (Element item : items) {
                            String title = item.text().trim();
                            String link = item.attr("abs:href");

                            if (link.isEmpty() || !link.startsWith("http")) continue;

                            if (AdFilterUtil.isAd(title, link)) {
                                adBlocked++;
                                continue;
                            }

                            if (title.length() < 3) continue;
                            if (title.matches("^[0-9]+$")) continue;
                            if (title.matches("^[^a-zA-Z0-9\\p{L}]+$")) continue;

                            displayList.add(title);
                            parsedLinks.add(link);
                            if (displayList.size() >= 30) break;
                        }
                    } catch (IOException e) {
                        errorMsg = "Lỗi: " + e.getMessage();
                    }

                    final int finalAdBlocked = adBlocked;
                    final String finalError = errorMsg;
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed() || call.isCanceled()) return;
                        btnFetch.setEnabled(true);

                        if (finalError != null) {
                            showEmpty(finalError);
                            return;
                        }

                        fetchedLinkList = new ArrayList<>(parsedLinks);
                        fetchedTitleList = new ArrayList<>(displayList);
                        showingBookmarks = false;
                        btnBookmarks.setText("Đã lưu");

                        linkList.clear();
                        fullLinkList.clear();
                        fullTitleList.clear();
                        linkList.addAll(parsedLinks);
                        fullLinkList.addAll(parsedLinks);
                        fullTitleList.addAll(displayList);

                        if (finalAdBlocked > 0) {
                            Toast.makeText(MainActivity.this,
                                    "🚫 Đã chặn " + finalAdBlocked + " quảng cáo",
                                    Toast.LENGTH_SHORT).show();
                        }

                        if (displayList.isEmpty()) {
                            showEmpty("Không tìm thấy dữ liệu phù hợp");
                        } else {
                            refreshBookmarkCache();
                            currentListAdapter = new BookmarkAdapter(
                                    MainActivity.this, displayList, new ArrayList<>(linkList));
                            listView.setAdapter(currentListAdapter);
                            showList();
                            Toast.makeText(MainActivity.this,
                                    "📋 Đã lấy " + displayList.size() + " kết quả",
                                    Toast.LENGTH_SHORT).show();
                        }
                    });
                });
            }

            @Override
            public void onFailure(@NonNull Call<ResponseBody> call,
                                  @NonNull Throwable t) {
                if (call.isCanceled() || call != currentFetchCall) return;
                currentFetchCall = null;
                if (isFinishing() || isDestroyed()) return;
                btnFetch.setEnabled(true);
                if (isSslError(t)) {
                    lastFailedUrl = url;
                    showEmpty(formatNetworkError(t), true);
                } else {
                    showEmpty(formatNetworkError(t), false);
                }
            }
        });
    }

    private boolean isSslError(Throwable t) {
        Throwable cur = t;
        while (cur != null) {
            if (cur instanceof SSLException || cur instanceof CertPathValidatorException) {
                return true;
            }
            cur = cur.getCause();
        }
        return false;
    }

    private boolean isCleartextError(Throwable t) {
        Throwable cur = t;
        while (cur != null) {
            String msg = cur.getMessage();
            if (cur instanceof UnknownServiceException
                    || (msg != null && msg.toUpperCase(Locale.ROOT).contains("CLEARTEXT"))) {
                return true;
            }
            cur = cur.getCause();
        }
        return false;
    }

    private String formatNetworkError(Throwable t) {
        if (isCleartextError(t)) {
            return "Trang web dùng HTTP không bảo mật.\n" +
                    "Ứng dụng chỉ hỗ trợ kết nối HTTPS (thử đổi sang https://).";
        }
        if (isSslError(t)) {
            return "Không thể xác minh chứng chỉ bảo mật (SSL) của trang web.\n" +
                    "Trang có thể thiếu chứng chỉ trung gian, bị nhà mạng chặn, " +
                    "hoặc thiết bị Android quá cũ.";
        }
        if (t instanceof UnknownHostException) {
            return "Không tìm thấy máy chủ. Vui lòng kiểm tra tên miền hoặc kết nối mạng.";
        }
        if (t instanceof SocketTimeoutException) {
            return "Kết nối quá thời gian chờ. Vui lòng thử lại.";
        }
        if (t instanceof ConnectException) {
            return "Không thể kết nối tới máy chủ. Vui lòng thử lại sau.";
        }
        String msg = t.getMessage();
        return "Lỗi kết nối: " + (msg != null && !msg.isEmpty() ? msg : t.getClass().getSimpleName());
    }

    @Override
    protected void onDestroy() {
        if (currentFetchCall != null) {
            currentFetchCall.cancel();
            currentFetchCall = null;
        }
        parseExecutor.shutdownNow();
        if (dbHelper != null) dbHelper.close();
        if (continueWatchingHelper != null) continueWatchingHelper.close();
        super.onDestroy();
    }

    // ============================================================
    // TRẠNG THÁI UI
    // ============================================================
    private void showLoading() {
        loadingLayout.setVisibility(View.VISIBLE);
        emptyLayout.setVisibility(View.GONE);
        listView.setVisibility(View.GONE);
    }

    private void showEmpty(String message) {
        showEmpty(message, false);
    }

    private void showEmpty(String message, boolean allowOpenInBrowser) {
        loadingLayout.setVisibility(View.GONE);
        emptyLayout.setVisibility(View.VISIBLE);
        listView.setVisibility(View.GONE);
        tvEmptyMessage.setText(message);
        if (btnOpenInBrowser != null) {
            btnOpenInBrowser.setVisibility(allowOpenInBrowser ? View.VISIBLE : View.GONE);
        }
    }

    private void showList() {
        loadingLayout.setVisibility(View.GONE);
        emptyLayout.setVisibility(View.GONE);
        listView.setVisibility(View.VISIBLE);
    }

    // ============================================================
    // TÌM KIẾM
    // ============================================================
    private void searchInList(String keyword, boolean showToast) {
        List<String> searchResults = new ArrayList<>();
        List<String> searchLinks = new ArrayList<>();

        String lowerKeyword = keyword.toLowerCase(Locale.getDefault());
        for (int i = 0; i < fullTitleList.size(); i++) {
            if (fullTitleList.get(i).toLowerCase(Locale.getDefault())
                    .contains(lowerKeyword)) {
                searchResults.add(fullTitleList.get(i));
                searchLinks.add(fullLinkList.get(i));
            }
        }

        if (searchResults.isEmpty()) {
            showEmpty("Không tìm thấy kết quả cho \"" + keyword + "\"");
            return;
        }

        linkList = searchLinks;
        currentListAdapter = new BookmarkAdapter(this, searchResults, linkList);
        listView.setAdapter(currentListAdapter);
        showList();
        if (showToast) {
            Toast.makeText(this, "Tìm thấy " + searchResults.size() + " kết quả",
                    Toast.LENGTH_SHORT).show();
        }
    }

    // ============================================================
    // LỊCH SỬ LINK
    // ============================================================
    private void loadUrlHistory() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String saved = prefs.getString(KEY_URL_HISTORY, "");
        urlHistoryList.clear();
        if (!saved.isEmpty()) {
            String[] parts = saved.split("\\|\\|\\|");
            for (String p : parts) {
                if (!p.trim().isEmpty()) urlHistoryList.add(p);
            }
        }
    }

    private void saveUrlHistory() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        prefs.edit().putString(KEY_URL_HISTORY,
                String.join("|||", urlHistoryList)).apply();
    }

    private void addToUrlHistory(String url) {
        urlHistoryList.remove(url);
        urlHistoryList.add(0, url);
        while (urlHistoryList.size() > MAX_HISTORY) {
            urlHistoryList.remove(urlHistoryList.size() - 1);
        }
        if (urlHistoryAdapter != null) {
            urlHistoryAdapter.clear();
            urlHistoryAdapter.addAll(urlHistoryList);
            urlHistoryAdapter.notifyDataSetChanged();
        }
        saveUrlHistory();
    }

    // ============================================================
    // BOOKMARK
    // ============================================================
    private void refreshBookmarkCache() {
        bookmarkedLinks.clear();
        for (DatabaseHelper.BookmarkItem item : dbHelper.getAllBookmarks()) {
            if (item.link != null) {
                bookmarkedLinks.add(item.link);
            }
        }
    }

    private void restoreActiveList() {
        if (showingBookmarks) {
            showBookmarks();
        } else {
            showFetchedResults();
        }
    }

    private void showFetchedResults() {
        showingBookmarks = false;
        btnBookmarks.setText("Đã lưu");
        if (fetchedTitleList.isEmpty()) {
            showEmpty("Nhập link ở trên và bấm mũi tên để bắt đầu");
            return;
        }
        linkList = new ArrayList<>(fetchedLinkList);
        fullLinkList = new ArrayList<>(fetchedLinkList);
        fullTitleList = new ArrayList<>(fetchedTitleList);
        currentListAdapter = new BookmarkAdapter(
                this, new ArrayList<>(fetchedTitleList), new ArrayList<>(fetchedLinkList));
        listView.setAdapter(currentListAdapter);
        showList();
    }

    private void showBookmarks() {
        List<DatabaseHelper.BookmarkItem> bookmarks = dbHelper.getAllBookmarks();

        if (bookmarks.isEmpty()) {
            showingBookmarks = false;
            btnBookmarks.setText("Đã lưu");
            showEmpty("Chưa có phim nào được lưu\nBấm ☆ trong danh sách để lưu lại");
            return;
        }

        List<String> titles = new ArrayList<>();
        List<String> links = new ArrayList<>();
        bookmarkedLinks.clear();

        for (DatabaseHelper.BookmarkItem item : bookmarks) {
            titles.add(item.title);
            links.add(item.link);
            if (item.link != null) bookmarkedLinks.add(item.link);
        }

        showingBookmarks = true;
        btnBookmarks.setText(!fetchedLinkList.isEmpty() ? "Kết quả" : "Đã lưu");

        linkList = new ArrayList<>(links);
        fullLinkList = new ArrayList<>(links);
        fullTitleList = new ArrayList<>(titles);

        currentListAdapter = new BookmarkAdapter(this, titles, links);
        listView.setAdapter(currentListAdapter);
        showList();
        Toast.makeText(this, "Có " + bookmarks.size() + " bookmark",
                Toast.LENGTH_SHORT).show();
    }

    // ============================================================
    // BOOKMARK ADAPTER (ViewHolder + cache Set<String>)
    // ============================================================
    private static class ItemViewHolder {
        TextView tvTitle;
        TextView tvDomain;
        ImageButton btnBookmark;
    }

    private class BookmarkAdapter extends ArrayAdapter<String> {
        private final Context context;
        private final List<String> titles;
        private final List<String> links;

        public BookmarkAdapter(Context context, List<String> titles,
                               List<String> links) {
            super(context, R.layout.list_item, titles);
            this.context = context;
            this.titles = titles;
            this.links = links;
        }

        @NonNull
        @Override
        public View getView(int position, View convertView,
                            @NonNull ViewGroup parent) {
            ItemViewHolder holder;
            if (convertView == null) {
                LayoutInflater inflater = LayoutInflater.from(context);
                convertView = inflater.inflate(R.layout.list_item, parent, false);
                holder = new ItemViewHolder();
                holder.tvTitle = convertView.findViewById(R.id.tvTitle);
                holder.tvDomain = convertView.findViewById(R.id.tvDomain);
                holder.btnBookmark = convertView.findViewById(R.id.btnBookmark);
                convertView.setTag(holder);
            } else {
                holder = (ItemViewHolder) convertView.getTag();
            }

            String title = titles.get(position);
            String link = links.get(position);

            holder.tvTitle.setText(title);
            holder.tvDomain.setText(extractDomain(link));

            boolean saved = bookmarkedLinks.contains(link);
            holder.btnBookmark.setImageResource(
                    saved ? R.drawable.ic_star_filled : R.drawable.ic_star_border);

            holder.btnBookmark.setOnClickListener(v -> {
                if (bookmarkedLinks.contains(link)) {
                    dbHelper.deleteBookmarkByLink(link);
                    bookmarkedLinks.remove(link);
                    holder.btnBookmark.setImageResource(R.drawable.ic_star_border);
                    Toast.makeText(context, "Đã xóa khỏi bookmark",
                            Toast.LENGTH_SHORT).show();
                } else {
                    dbHelper.addBookmark(title, link);
                    bookmarkedLinks.add(link);
                    holder.btnBookmark.setImageResource(R.drawable.ic_star_filled);
                    Toast.makeText(context, "Đã thêm bookmark",
                            Toast.LENGTH_SHORT).show();
                }
            });

            convertView.setOnClickListener(v -> {
                if (!link.isEmpty()) {
                    openInWebView(link);
                } else {
                    Toast.makeText(context, "Không có link để mở",
                            Toast.LENGTH_SHORT).show();
                }
            });

            return convertView;
        }

        private String extractDomain(String link) {
            try {
                String host = Uri.parse(link).getHost();
                return host != null ? host.replaceFirst("^www\\.", "") : "";
            } catch (Exception e) {
                return "";
            }
        }
    }
}