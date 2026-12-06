package com.javadocassistant.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.generation.TestPassages;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PassageSearchServiceTest {

    private final List<String> calls = new ArrayList<>();
    private final PassageSearchService service = new PassageSearchService((question, k) -> {
        calls.add(question + "/" + k);
        return TestPassages.three();
    }, 5);

    @Test
    void usesTheDefaultKAndStripsTheQuery() {
        var found = service.find("  builder pattern ", null);

        assertThat(calls).containsExactly("builder pattern/5");
        assertThat(found.k()).isEqualTo(5);
        assertThat(found.query()).isEqualTo("builder pattern");
        assertThat(found.passages()).hasSize(3);
    }

    @Test
    void usesTheRequestedK() {
        service.find("builder", 8);

        assertThat(calls).containsExactly("builder/8");
    }
}
