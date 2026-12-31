package com.example.mediacatalog.util;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tách tên phim và số tập từ tiêu đề trang web phim/anime.
 */
public final class EpisodeParser {

    private static final Pattern EPISODE_PATTERN = Pattern.compile(
            "(Tập|tập|Tap|Ep|EP|Episode|Phần)\\s*\\d+",
            Pattern.CASE_INSENSITIVE);

    private EpisodeParser() {}

    public static String extractEpisode(String title) {
        if (title == null || title.isEmpty()) return "";
        Matcher m = EPISODE_PATTERN.matcher(title);
        return m.find() ? m.group().trim() : "";
    }

    public static String extractMovieTitle(String title) {
        if (title == null || title.isEmpty()) return "";
        String cleaned = title.replaceAll(
                "\\s*[-–|]?\\s*(Tập|tập|Tap|Ep|EP|Episode|Phần)\\s*\\d+.*$",
                "").trim();
        return cleaned.isEmpty() ? title.trim() : cleaned;
    }

    public static boolean isLikelyHomePage(String title) {
        if (title == null) return true;
        String trimmed = title.trim();
        if (trimmed.length() < 5) return true;
        String lower = trimmed.toLowerCase(Locale.getDefault());
        return lower.contains("trang chủ") || lower.contains("home");
    }
}
