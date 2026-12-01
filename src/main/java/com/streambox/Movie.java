package com.streambox;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public class Movie {
    private final String title;
    private final String youtubeId;
    private final String category;
    private final String thumbnailUrl;

    public Movie(String title, String youtubeId, String category, String imageUrl) {
        this.title = title;
        this.youtubeId = youtubeId;
        this.category = category;
        if (imageUrl != null && !imageUrl.isBlank()) {
            this.thumbnailUrl = imageUrl;          // <-- your pasted address
        } else {
            String seed = URLEncoder.encode(title, StandardCharsets.UTF_8);
            this.thumbnailUrl = "https://picsum.photos/seed/" + seed + "/180/260";
        }
    }

    public String getTitle() { return title; }
    public String getYoutubeId() { return youtubeId; }
    public String getCategory() { return category; }
    public String getThumbnailUrl() { return thumbnailUrl; }
}