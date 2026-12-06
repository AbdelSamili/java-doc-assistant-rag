package com.javadocassistant.api;

import com.javadocassistant.api.dto.SourceSummaryView;
import com.javadocassistant.service.CorpusCatalog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1")
@Tag(name = "Corpus")
class SourcesController {

    private final CorpusCatalog catalog;

    SourcesController(CorpusCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/sources")
    @Operation(summary = "Liste du corpus indexé : titre, type de source, nombre de chunks")
    List<SourceSummaryView> sources() {
        return catalog.sources().stream().map(SourceSummaryView::from).toList();
    }
}
