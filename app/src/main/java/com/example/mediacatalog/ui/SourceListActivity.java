package com.example.mediacatalog.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.mediacatalog.R;
import com.example.mediacatalog.data.SourceModel;
import com.example.mediacatalog.data.SourceRepository;
import com.example.mediacatalog.util.EdgeToEdgeHelper;
import com.google.android.material.appbar.MaterialToolbar;

import java.util.ArrayList;
import java.util.List;

public class SourceListActivity extends AppCompatActivity {

    private RecyclerView recyclerView;
    private SourceAdapter adapter;
    private LinearLayout layoutLoading, layoutEmpty;
    private TextView tvEmptyMessage;
    private Button btnRetry, btnRefresh;
    private SourceRepository repository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_source_list);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        EdgeToEdgeHelper.apply(this, toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        recyclerView = findViewById(R.id.recyclerViewSources);
        layoutLoading = findViewById(R.id.layoutLoading);
        layoutEmpty = findViewById(R.id.layoutEmpty);
        tvEmptyMessage = findViewById(R.id.tvEmptyMessage);
        btnRetry = findViewById(R.id.btnRetry);
        btnRefresh = findViewById(R.id.btnRefreshSources);

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new SourceAdapter(new ArrayList<>(), source -> {
            Intent intent = new Intent(SourceListActivity.this, WebViewActivity.class);
            intent.putExtra("url", source.getUrl());
            startActivity(intent);
        });
        recyclerView.setAdapter(adapter);

        repository = SourceRepository.getInstance();

        loadSources(false);

        btnRefresh.setOnClickListener(v -> loadSources(true));
        btnRetry.setOnClickListener(v -> loadSources(true));
    }

    private void loadSources(boolean forceRefresh) {
        showLoading(true);
        repository.loadSources(this, forceRefresh, new SourceRepository.OnSourcesLoadedListener() {
            @Override
            public void onSuccess(List<SourceModel> sources) {
                showLoading(false);
                if (sources.isEmpty()) {
                    showEmpty("Không có nguồn phim nào");
                } else {
                    adapter.updateData(sources);
                    showList();
                }
            }

            @Override
            public void onError(String error) {
                showLoading(false);
                showEmpty(error);
            }
        });
    }

    private void showLoading(boolean show) {
        layoutLoading.setVisibility(show ? View.VISIBLE : View.GONE);
        recyclerView.setVisibility(show ? View.GONE : View.VISIBLE);
        layoutEmpty.setVisibility(View.GONE);
    }

    private void showEmpty(String message) {
        layoutEmpty.setVisibility(View.VISIBLE);
        recyclerView.setVisibility(View.GONE);
        layoutLoading.setVisibility(View.GONE);
        tvEmptyMessage.setText(message);
    }

    private void showList() {
        layoutEmpty.setVisibility(View.GONE);
        recyclerView.setVisibility(View.VISIBLE);
        layoutLoading.setVisibility(View.GONE);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}