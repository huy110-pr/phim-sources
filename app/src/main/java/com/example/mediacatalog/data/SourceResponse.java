package com.example.mediacatalog.data;

import java.util.List;

/**
 * Map đúng cấu trúc JSON gốc: { "version": 1, "updated_at": "...", "sources": [...] }
 * SourceRepository dùng Gson để parse trực tiếp vào class này.
 */
public class SourceResponse {
    private int version;
    private String updated_at;
    private List<SourceModel> sources;

    public int getVersion() { return version; }
    public String getUpdatedAt() { return updated_at; }
    public List<SourceModel> getSources() { return sources; }
}