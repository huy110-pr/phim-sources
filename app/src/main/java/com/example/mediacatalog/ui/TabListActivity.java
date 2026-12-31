package com.example.mediacatalog.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.MenuItem;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.mediacatalog.R;
import com.example.mediacatalog.model.WebTab;
import com.example.mediacatalog.util.EdgeToEdgeHelper;
import com.example.mediacatalog.util.SettingsManager;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;

import java.util.ArrayList;
import java.util.List;

public class TabListActivity extends AppCompatActivity {

    private RecyclerView recyclerView;
    private TabAdapter adapter;
    private TextView tvTabCount;
    private TabManager tabManager;
    private int lastKnownThemeMode;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tab_list);

        // Ghi nhớ theme
        lastKnownThemeMode = new SettingsManager(this).getDarkMode();

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        EdgeToEdgeHelper.apply(this, toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        recyclerView = findViewById(R.id.recyclerViewTabs);
        tvTabCount = findViewById(R.id.tvTabCount);
        ExtendedFloatingActionButton fabNewTab = findViewById(R.id.fabNewTab);

        tabManager = TabManager.getInstance();

        recyclerView.setLayoutManager(new GridLayoutManager(this, 2));
        adapter = new TabAdapter(
                tabManager.getAllTabs(),
                tabManager.getActiveTabId(),
                new TabAdapter.OnTabActionListener() {
                    @Override
                    public void onTabClick(WebTab tab) {
                        Intent result = new Intent();
                        result.putExtra("switch_to_tab_id", tab.getId());
                        setResult(RESULT_OK, result);
                        finish();
                    }

                    @Override
                    public void onTabClose(WebTab tab) {
                        tabManager.closeTab(tab.getId());
                        refreshList();

                        if (tabManager.getTabCount() == 0) {
                            setResult(RESULT_OK);
                            finish();
                        }
                    }
                }
        );
        recyclerView.setAdapter(adapter);

        fabNewTab.setOnClickListener(v -> {
            Intent result = new Intent();
            result.putExtra("open_new_tab", true);
            setResult(RESULT_OK, result);
            finish();
        });

        refreshList();
    }

    @Override
    protected void onResume() {
        super.onResume();
        int currentMode = new SettingsManager(this).getDarkMode();
        if (currentMode != lastKnownThemeMode) {
            lastKnownThemeMode = currentMode;
            recreate();
        }
    }

    private void refreshList() {
        List<WebTab> tabs = new ArrayList<>(tabManager.getAllTabs());
        adapter.updateData(tabs, tabManager.getActiveTabId());
        tvTabCount.setText(tabs.size() + " tab");
    }

    @Override
    public boolean onCreateOptionsMenu(android.view.Menu menu) {
        getMenuInflater().inflate(R.menu.tab_list_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_close_all) {
            tabManager.closeAllTabs();
            Toast.makeText(this, "Đã đóng tất cả tab", Toast.LENGTH_SHORT).show();
            setResult(RESULT_OK);
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}