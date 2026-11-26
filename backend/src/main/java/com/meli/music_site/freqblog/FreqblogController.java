package com.meli.music_site.freqblog;

import com.meli.music_site.freqblog.dto.BulkLookupItem;
import com.meli.music_site.freqblog.dto.BulkLookupResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/freqblog")
public class FreqblogController {

    static final int MAX_BULK_ITEMS = 200;

    private final FreqblogService freqblogService;

    public FreqblogController(FreqblogService freqblogService) {
        this.freqblogService = freqblogService;
    }

    // POST /api/v1/freqblog/bulk  body: [{"track": "...", "artist": "...", "isrc": "..."}, ...]
    @PostMapping("/bulk")
    public BulkLookupResponse bulkLookup(@RequestBody List<BulkLookupItem> items) {
        if (items.isEmpty() || items.size() > MAX_BULK_ITEMS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Send between 1 and " + MAX_BULK_ITEMS + " items");
        }
        if (items.stream().anyMatch(item -> item == null || !item.hasQuery())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Every item needs a track or an isrc");
        }
        return freqblogService.bulkLookup(items);
    }
}
