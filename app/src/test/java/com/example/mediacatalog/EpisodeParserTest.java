package com.example.mediacatalog;

import com.example.mediacatalog.util.EpisodeParser;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class EpisodeParserTest {

    @Test
    public void extractsVietnameseAndEnglishEpisodes() {
        assertEquals("Tập 12", EpisodeParser.extractEpisode("One Piece - Tập 12 VietSub"));
        assertEquals("tập 3", EpisodeParser.extractEpisode("Doraemon tập 3 thuyết minh"));
        assertEquals("EP 5", EpisodeParser.extractEpisode("Attack on Titan | EP 5 HD"));
        assertEquals("Phần 2", EpisodeParser.extractEpisode("Solo Leveling - Phần 2"));
        assertEquals("", EpisodeParser.extractEpisode("Phim Lẻ Hành Động 2026"));
    }

    @Test
    public void extractsCleanMovieTitle() {
        assertEquals("One Piece", EpisodeParser.extractMovieTitle("One Piece - Tập 12 VietSub"));
        assertEquals("Attack on Titan", EpisodeParser.extractMovieTitle("Attack on Titan | EP 5 HD"));
        assertEquals("Doraemon", EpisodeParser.extractMovieTitle("Doraemon tập 3 thuyết minh"));
        assertEquals("Phim Lẻ 2026", EpisodeParser.extractMovieTitle("Phim Lẻ 2026"));
    }

    @Test
    public void detectsLikelyHomePages() {
        assertTrue(EpisodeParser.isLikelyHomePage("Trang chủ - Phim hay"));
        assertTrue(EpisodeParser.isLikelyHomePage("Home"));
        assertTrue(EpisodeParser.isLikelyHomePage("abc"));
        assertFalse(EpisodeParser.isLikelyHomePage("Conan - Tập 100"));
    }
}
