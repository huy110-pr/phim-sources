package com.example.mediacatalog;

import com.example.mediacatalog.data.SourceModel;
import com.example.mediacatalog.data.SourceRepository;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class SourceRepositoryTest {

    @Test
    public void filtersOutNonHttpsAndInvalidSources() {
        String json = "{"
                + "\"version\": 1,"
                + "\"updated_at\": \"2026-12-31\","
                + "\"sources\": ["
                + "  {\"id\":\"ok1\",\"name\":\"Safe\",\"url\":\"https://example.com/\"},"
                + "  {\"id\":\"bad1\",\"name\":\"Http\",\"url\":\"http://insecure.example.com/\"},"
                + "  {\"id\":\"bad2\",\"name\":\"NoUrl\",\"url\":\"\"},"
                + "  null,"
                + "  {\"id\":\"ok2\",\"name\":\"Safe2\",\"url\":\"HTTPS://anime.example.org/\"}"
                + "]"
                + "}";

        List<SourceModel> parsed = SourceRepository.parseSourcesJson(json);
        assertNotNull(parsed);
        assertEquals(2, parsed.size());
        assertEquals("ok1", parsed.get(0).getId());
        assertEquals("ok2", parsed.get(1).getId());
    }

    @Test
    public void returnsNullForMissingSourcesField() {
        assertNull(SourceRepository.parseSourcesJson("{}"));
        assertNull(SourceRepository.parseSourcesJson("null"));
    }
}
