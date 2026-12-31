package com.example.mediacatalog.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.net.Uri;
import android.net.VpnService;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.content.ContextCompat;

import com.example.mediacatalog.R;
import com.example.mediacatalog.data.DatabaseHelper;
import com.example.mediacatalog.service.DnsVpnService;
import com.example.mediacatalog.util.AdFilterUtil;
import com.example.mediacatalog.util.EdgeToEdgeHelper;
import com.example.mediacatalog.util.SettingsManager;
import com.example.mediacatalog.worker.UpdateCheckWorker;
import com.google.android.material.appbar.MaterialToolbar;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SettingsActivity extends AppCompatActivity {

    private SettingsManager settingsManager;
    private DatabaseHelper dbHelper;
    private SwitchCompat switchDarkMode;
    private SwitchCompat switchVpn;
    private SwitchCompat switchDoh;
    private SwitchCompat switchAutoUpdate;
    private TextView tvVpnStatus;
    private TextView tvBlocklistCount;
    private RadioGroup radioGroupTheme;
    private RadioButton radioSystem, radioLight, radioDark;
    private RadioGroup radioGroupDns;
    private RadioButton radioDnsCloudflare, radioDnsAdGuard;
    private boolean isUpdatingUI = false;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<Intent> vpnPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    onVpnPermissionGranted();
                } else {
                    syncVpnUi(false);
                    Toast.makeText(this, "Quyền VPN bị từ chối", Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<String> exportBookmarksLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json"), uri -> {
                if (uri != null) exportBookmarksToUri(uri);
            });

    private final ActivityResultLauncher<String[]> importBookmarksLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) importBookmarksFromUri(uri);
            });

    private final BroadcastReceiver vpnStateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (DnsVpnService.ACTION_STATE_CHANGED.equals(intent.getAction())) {
                boolean active = intent.getBooleanExtra(DnsVpnService.EXTRA_RUNNING, false);
                syncVpnUi(active);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        EdgeToEdgeHelper.apply(this, toolbar);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        settingsManager = new SettingsManager(this);
        dbHelper = new DatabaseHelper(this);

        switchDarkMode = findViewById(R.id.switchDarkMode);
        switchVpn = findViewById(R.id.switchVpn);
        switchDoh = findViewById(R.id.switchDoh);
        switchAutoUpdate = findViewById(R.id.switchAutoUpdate);
        tvVpnStatus = findViewById(R.id.tvVpnStatus);
        tvBlocklistCount = findViewById(R.id.tvBlocklistCount);
        radioGroupTheme = findViewById(R.id.radioGroupTheme);
        radioSystem = findViewById(R.id.radioSystem);
        radioLight = findViewById(R.id.radioLight);
        radioDark = findViewById(R.id.radioDark);
        radioGroupDns = findViewById(R.id.radioGroupDns);
        radioDnsCloudflare = findViewById(R.id.radioDnsCloudflare);
        radioDnsAdGuard = findViewById(R.id.radioDnsAdGuard);
        TextView tvVersion = findViewById(R.id.tvVersion);

        tvVersion.setText(getString(R.string.app_name) + " v1.0");

        int currentMode = settingsManager.getDarkMode();
        updateUIFromMode(currentMode);

        switchDarkMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isUpdatingUI) return;
            int newMode = isChecked ? SettingsManager.MODE_DARK : SettingsManager.MODE_LIGHT;
            settingsManager.setDarkMode(newMode);
            updateUIFromMode(newMode);
            Toast.makeText(this,
                    isChecked ? "Đã bật chế độ tối" : "Đã tắt chế độ tối",
                    Toast.LENGTH_SHORT).show();
        });

        radioGroupTheme.setOnCheckedChangeListener((group, checkedId) -> {
            if (isUpdatingUI) return;
            int newMode;
            if (checkedId == R.id.radioLight) {
                newMode = SettingsManager.MODE_LIGHT;
            } else if (checkedId == R.id.radioDark) {
                newMode = SettingsManager.MODE_DARK;
            } else {
                newMode = SettingsManager.MODE_SYSTEM;
            }
            settingsManager.setDarkMode(newMode);
            updateSwitchFromMode(newMode);
        });

        // ============ DNS Provider & DoH ============
        SharedPreferences vpnPrefs = getSharedPreferences(DnsVpnService.PREFS_SETTINGS, MODE_PRIVATE);
        String savedProvider = vpnPrefs.getString(
                DnsVpnService.KEY_DNS_PROVIDER, DnsVpnService.DNS_PROVIDER_CLOUDFLARE);
        boolean savedDoh = vpnPrefs.getBoolean(DnsVpnService.KEY_DOH_ENABLED, true);
        isUpdatingUI = true;
        if (DnsVpnService.DNS_PROVIDER_ADGUARD.equals(savedProvider)) {
            radioDnsAdGuard.setChecked(true);
        } else {
            radioDnsCloudflare.setChecked(true);
        }
        switchDoh.setChecked(savedDoh);
        isUpdatingUI = false;

        radioGroupDns.setOnCheckedChangeListener((group, checkedId) -> {
            if (isUpdatingUI) return;
            String provider = checkedId == R.id.radioDnsAdGuard
                    ? DnsVpnService.DNS_PROVIDER_ADGUARD
                    : DnsVpnService.DNS_PROVIDER_CLOUDFLARE;
            getSharedPreferences(DnsVpnService.PREFS_SETTINGS, MODE_PRIVATE)
                    .edit().putString(DnsVpnService.KEY_DNS_PROVIDER, provider).apply();
            restartVpnIfRunning("Đã chuyển sang " + getDnsLabel(), "Đã lưu DNS: " + getDnsLabel());
        });

        switchDoh.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isUpdatingUI) return;
            getSharedPreferences(DnsVpnService.PREFS_SETTINGS, MODE_PRIVATE)
                    .edit().putBoolean(DnsVpnService.KEY_DOH_ENABLED, isChecked).apply();
            restartVpnIfRunning(
                    "Đã chuyển sang " + getDnsLabel(),
                    isChecked ? "Đã bật mã hóa DNS (DoH)" : "Đã tắt DoH (dùng UDP 53)");
        });

        findViewById(R.id.rowOpenWarp).setOnClickListener(v -> openCloudflareWarpApp());

        refreshVpnStateFromSystem();

        switchVpn.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isUpdatingUI) return;
            if (isChecked) {
                requestVpnPermission();
            } else {
                stopVpnService();
            }
        });

        // ============ Custom Blocklist & Auto Update ============
        updateBlocklistSummary();
        findViewById(R.id.rowCustomBlocklist).setOnClickListener(v -> showCustomBlocklistDialog());

        isUpdatingUI = true;
        switchAutoUpdate.setChecked(UpdateCheckWorker.isPeriodicEnabled(this));
        isUpdatingUI = false;
        switchAutoUpdate.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isUpdatingUI) return;
            UpdateCheckWorker.setPeriodicEnabled(this, isChecked);
            Toast.makeText(this,
                    isChecked ? "Đã bật tự kiểm tra phim mới mỗi 6 giờ"
                            : "Đã tắt tự kiểm tra phim mới nền",
                    Toast.LENGTH_SHORT).show();
        });

        // ============ Export / Import Bookmark ============
        findViewById(R.id.rowExportBookmarks).setOnClickListener(v ->
                exportBookmarksLauncher.launch("mediacatalog_bookmarks.json"));

        findViewById(R.id.rowImportBookmarks).setOnClickListener(v ->
                importBookmarksLauncher.launch(new String[]{"application/json", "text/plain", "*/*"}));

        // ============ Xóa lịch sử link ============
        findViewById(R.id.rowClearHistory).setOnClickListener(v ->
                new android.app.AlertDialog.Builder(this)
                        .setTitle("Xóa lịch sử")
                        .setMessage("Bạn có chắc muốn xóa toàn bộ lịch sử link đã nhập?")
                        .setPositiveButton("Xóa", (dialog, which) -> {
                            SharedPreferences p = getSharedPreferences(
                                    "media_catalog_prefs", MODE_PRIVATE);
                            p.edit().remove("url_history").apply();
                            Toast.makeText(this, "Đã xóa lịch sử link",
                                    Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Hủy", null)
                        .show());
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter(DnsVpnService.ACTION_STATE_CHANGED);
        ContextCompat.registerReceiver(this, vpnStateReceiver, filter,
                ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshVpnStateFromSystem();
    }

    @Override
    protected void onStop() {
        super.onStop();
        try {
            unregisterReceiver(vpnStateReceiver);
        } catch (IllegalArgumentException ignored) {}
    }

    @Override
    protected void onDestroy() {
        ioExecutor.shutdownNow();
        if (dbHelper != null) dbHelper.close();
        super.onDestroy();
    }

    // ============================================================
    // EXPORT / IMPORT BOOKMARK JSON
    // ============================================================
    private void exportBookmarksToUri(Uri uri) {
        ioExecutor.execute(() -> {
            try {
                List<DatabaseHelper.BookmarkItem> bookmarks = dbHelper.getAllBookmarks();
                JSONArray array = new JSONArray();
                for (DatabaseHelper.BookmarkItem item : bookmarks) {
                    JSONObject obj = new JSONObject();
                    obj.put("title", item.title != null ? item.title : "");
                    obj.put("link", item.link != null ? item.link : "");
                    array.put(obj);
                }
                try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                    if (out == null) throw new IllegalStateException("Không thể mở file để ghi");
                    out.write(array.toString(2).getBytes(StandardCharsets.UTF_8));
                }
                int count = bookmarks.size();
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, "Đã xuất " + count + " bookmark",
                                Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, "Lỗi xuất bookmark: " + e.getMessage(),
                                Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void importBookmarksFromUri(Uri uri) {
        ioExecutor.execute(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IllegalStateException("Không thể mở file đã chọn");
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int read;
                while ((read = in.read(chunk)) != -1) {
                    buffer.write(chunk, 0, read);
                }
                JSONArray array = new JSONArray(buffer.toString(StandardCharsets.UTF_8.name()));
                int imported = 0;
                int skipped = 0;
                for (int i = 0; i < array.length(); i++) {
                    JSONObject obj = array.optJSONObject(i);
                    if (obj == null) continue;
                    String title = obj.optString("title", "").trim();
                    String link = obj.optString("link", "").trim();
                    if (link.isEmpty()) continue;
                    if (dbHelper.addBookmarkIfNotExists(title, link)) {
                        imported++;
                    } else {
                        skipped++;
                    }
                }
                int finalImported = imported;
                int finalSkipped = skipped;
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this,
                                "Đã nhập " + finalImported + " bookmark (bỏ qua " + finalSkipped + " trùng)",
                                Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, "File JSON không hợp lệ: " + e.getMessage(),
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
    }

    // ============================================================
    // DANH SÁCH CHẶN CÁ NHÂN
    // ============================================================
    private void updateBlocklistSummary() {
        int count = AdFilterUtil.getCustomHosts().size();
        tvBlocklistCount.setText(count == 0
                ? "Chưa có tên miền tùy chỉnh — bấm để thêm"
                : count + " tên miền đang chặn thêm");
    }

    private void showCustomBlocklistDialog() {
        List<String> hosts = AdFilterUtil.getCustomHosts();
        String[] items = hosts.toArray(new String[0]);

        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this)
                .setTitle("Tên miền chặn cá nhân")
                .setPositiveButton("Thêm tên miền", (d, w) -> showAddBlockedHostDialog())
                .setNegativeButton("Đóng", null);

        if (items.length == 0) {
            builder.setMessage("Chưa có tên miền nào.\nBấm \"Thêm tên miền\" để chặn quảng cáo riêng cho cả WebView và DNS VPN.");
        } else {
            builder.setItems(items, (d, which) -> {
                String selected = items[which];
                new android.app.AlertDialog.Builder(this)
                        .setTitle("Xóa tên miền?")
                        .setMessage("Bỏ chặn \"" + selected + "\"?")
                        .setPositiveButton("Xóa", (d2, w2) -> {
                            AdFilterUtil.removeCustomHost(this, selected);
                            updateBlocklistSummary();
                            Toast.makeText(this, "Đã bỏ chặn " + selected, Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Hủy", null)
                        .show();
            });
        }
        builder.show();
    }

    private void showAddBlockedHostDialog() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint("vd: ads.example.com");
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        FrameLayout container = new FrameLayout(this);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(input);

        new android.app.AlertDialog.Builder(this)
                .setTitle("Thêm tên miền chặn")
                .setView(container)
                .setPositiveButton("Thêm", (d, w) -> {
                    String raw = input.getText().toString().trim();
                    if (AdFilterUtil.addCustomHost(this, raw)) {
                        updateBlocklistSummary();
                        Toast.makeText(this, "Đã thêm vào danh sách chặn", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "Tên miền không hợp lệ hoặc đã tồn tại",
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    // ============================================================
    // VPN & DNS HELPERS
    // ============================================================
    private void restartVpnIfRunning(String runningMsg, String idleMsg) {
        if (DnsVpnService.isRunning()) {
            Intent restart = new Intent(this, DnsVpnService.class);
            restart.setAction(DnsVpnService.ACTION_RESTART);
            try {
                ContextCompat.startForegroundService(this, restart);
                updateVpnStatus(true);
                Toast.makeText(this, runningMsg, Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "Không thể khởi động lại VPN: " + e.getMessage(),
                        Toast.LENGTH_SHORT).show();
            }
        } else {
            Toast.makeText(this, idleMsg, Toast.LENGTH_SHORT).show();
        }
    }

    private void openCloudflareWarpApp() {
        final String warpPkg = "com.cloudflare.onedotonedotonedotone";
        Intent launch = getPackageManager().getLaunchIntentForPackage(warpPkg);
        if (launch != null) {
            try {
                startActivity(launch);
                return;
            } catch (Exception ignored) {}
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("market://details?id=" + warpPkg)));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/apps/details?id=" + warpPkg)));
            } catch (Exception ex) {
                Toast.makeText(this, "Không tìm thấy app Cloudflare 1.1.1.1 hoặc cửa hàng ứng dụng",
                        Toast.LENGTH_SHORT).show();
            }
        }
    }

    private String getDnsLabel() {
        SharedPreferences prefs = getSharedPreferences(DnsVpnService.PREFS_SETTINGS, MODE_PRIVATE);
        String provider = prefs.getString(
                DnsVpnService.KEY_DNS_PROVIDER, DnsVpnService.DNS_PROVIDER_CLOUDFLARE);
        boolean doh = prefs.getBoolean(DnsVpnService.KEY_DOH_ENABLED, true);
        if (DnsVpnService.DNS_PROVIDER_ADGUARD.equals(provider)) {
            return doh ? "AdGuard DoH (mã hóa)" : "AdGuard DNS 94.140.14.14";
        }
        return doh ? "Cloudflare DoH (mã hóa)" : "Cloudflare DNS 1.1.1.1";
    }

    private void refreshVpnStateFromSystem() {
        boolean hasPermission = VpnService.prepare(this) == null;
        boolean actuallyRunning = hasPermission && DnsVpnService.isRunning();
        if (!actuallyRunning) {
            getSharedPreferences(DnsVpnService.PREFS_SETTINGS, MODE_PRIVATE)
                    .edit().putBoolean(DnsVpnService.KEY_VPN_ENABLED, false).apply();
        }
        syncVpnUi(actuallyRunning);
    }

    private void syncVpnUi(boolean isOn) {
        isUpdatingUI = true;
        switchVpn.setChecked(isOn);
        isUpdatingUI = false;
        updateVpnStatus(isOn);
    }

    private void updateUIFromMode(int mode) {
        isUpdatingUI = true;
        switch (mode) {
            case SettingsManager.MODE_DARK:
                switchDarkMode.setChecked(true);
                radioDark.setChecked(true);
                break;
            case SettingsManager.MODE_LIGHT:
                switchDarkMode.setChecked(false);
                radioLight.setChecked(true);
                break;
            case SettingsManager.MODE_SYSTEM:
            default:
                boolean isSystemDark = (getResources().getConfiguration().uiMode
                        & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                        == android.content.res.Configuration.UI_MODE_NIGHT_YES;
                switchDarkMode.setChecked(isSystemDark);
                radioSystem.setChecked(true);
                break;
        }
        isUpdatingUI = false;
    }

    private void updateSwitchFromMode(int mode) {
        isUpdatingUI = true;
        switch (mode) {
            case SettingsManager.MODE_DARK:
                switchDarkMode.setChecked(true);
                break;
            case SettingsManager.MODE_LIGHT:
                switchDarkMode.setChecked(false);
                break;
            case SettingsManager.MODE_SYSTEM:
            default:
                boolean isSystemDark = (getResources().getConfiguration().uiMode
                        & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                        == android.content.res.Configuration.UI_MODE_NIGHT_YES;
                switchDarkMode.setChecked(isSystemDark);
                break;
        }
        isUpdatingUI = false;
    }

    private void requestVpnPermission() {
        Intent intent = VpnService.prepare(this);
        if (intent != null) {
            vpnPermissionLauncher.launch(intent);
        } else {
            onVpnPermissionGranted();
        }
    }

    private void onVpnPermissionGranted() {
        try {
            Intent intent = new Intent(this, DnsVpnService.class);
            ContextCompat.startForegroundService(this, intent);
            syncVpnUi(true);
            Toast.makeText(this, "VPN đã bật - Chặn quảng cáo & " + getDnsLabel(),
                    Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            syncVpnUi(false);
            Toast.makeText(this, "Không thể bật VPN: " + e.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void stopVpnService() {
        Intent intent = new Intent(this, DnsVpnService.class);
        intent.setAction(DnsVpnService.ACTION_STOP);
        try {
            startService(intent);
        } catch (IllegalStateException ignored) {}
        getSharedPreferences(DnsVpnService.PREFS_SETTINGS, MODE_PRIVATE)
                .edit().putBoolean(DnsVpnService.KEY_VPN_ENABLED, false).apply();
        syncVpnUi(false);
        Toast.makeText(this, "VPN đã tắt", Toast.LENGTH_SHORT).show();
    }

    private void updateVpnStatus(boolean isOn) {
        if (isOn) {
            tvVpnStatus.setText("🟢 VPN đang bật — Chặn quảng cáo & " + getDnsLabel());
            tvVpnStatus.setTextColor(ContextCompat.getColor(this, R.color.primary_on_soft));
        } else {
            tvVpnStatus.setText("⚪ VPN đang tắt");
            tvVpnStatus.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        }
    }
}
