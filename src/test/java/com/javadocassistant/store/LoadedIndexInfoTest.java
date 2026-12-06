package com.javadocassistant.store;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.ingestion.index.ManifestStore;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LoadedIndexInfoTest {

    private static final Instant BUILT = Instant.parse("2026-12-06T10:00:00.227199200Z");

    @Test
    void matchesOnlyTheSameIndexBuild(@TempDir Path directory) throws Exception {
        var manifest = new ManifestStore(FakeIndex.write(directory, BUILT).manifest()).load().orElseThrow();
        var model = FakeIndex.MODEL.displayName();

        assertThat(new LoadedIndexInfo(model, 384, 4, BUILT, Instant.now()).matches(manifest)).isTrue();
        // Relue depuis PostgreSQL, la date n'a plus que des microsecondes.
        var fromDatabase = Instant.parse("2026-12-06T10:00:00.227199Z");
        assertThat(new LoadedIndexInfo(model, 384, 4, fromDatabase, Instant.now()).matches(manifest)).isTrue();
        assertThat(new LoadedIndexInfo(model, 384, 4, BUILT.plusSeconds(1), Instant.now()).matches(manifest))
                .isFalse();
        assertThat(new LoadedIndexInfo(model, 384, 3, BUILT, Instant.now()).matches(manifest)).isFalse();
        assertThat(new LoadedIndexInfo("other-model", 384, 4, BUILT, Instant.now()).matches(manifest)).isFalse();
    }

    @Test
    void datesRoundedByPostgresqlStillMatchTheManifest() {
        var manifest = Instant.parse("2026-12-06T16:00:00.123456789Z");
        var roundedByPostgresql = Instant.parse("2026-12-06T16:00:00.123457Z");

        assertThat(LoadedIndexInfo.sameMicrosecond(roundedByPostgresql, manifest)).isTrue();
        assertThat(LoadedIndexInfo.sameMicrosecond(manifest.plusMillis(1), manifest)).isFalse();
        assertThat(LoadedIndexInfo.sameMicrosecond(null, null)).isTrue();
        assertThat(LoadedIndexInfo.sameMicrosecond(null, manifest)).isFalse();
    }
}
