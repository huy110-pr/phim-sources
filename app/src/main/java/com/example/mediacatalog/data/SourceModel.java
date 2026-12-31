package com.example.mediacatalog.data;

public class SourceModel {
    private String id;
    private String name;
    private String url;
    private String category;
    private String icon;
    private String description;

    public SourceModel() {}

    public SourceModel(String id, String name, String url,
                       String category, String icon, String description) {
        this.id = id;
        this.name = name;
        this.url = url;
        this.category = category;
        this.icon = icon;
        this.description = description;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getIcon() { return icon; }
    public void setIcon(String icon) { this.icon = icon; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}