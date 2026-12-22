package com.searchsphere.indexing;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class IndexingController {

    private final IndexingService service;

    public IndexingController(IndexingService service) {
        this.service = service;
    }

    @PostMapping("/api/admin/reindex")
    public IndexingService.ReindexResult reindex() {
        return service.reindexAll();
    }
}
