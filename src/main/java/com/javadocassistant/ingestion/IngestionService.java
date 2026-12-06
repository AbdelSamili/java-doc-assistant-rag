package com.javadocassistant.ingestion;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.config.EmbeddingConfig;
import com.javadocassistant.ingestion.chunking.ChunkingParameters;
import com.javadocassistant.ingestion.chunking.StructuredChunker;
import com.javadocassistant.ingestion.html.StyleGuideHtmlReader;
import com.javadocassistant.ingestion.index.ChunksJsonlWriter;
import com.javadocassistant.ingestion.index.EmbeddingIndexer;
import com.javadocassistant.ingestion.index.IndexManifest;
import com.javadocassistant.ingestion.index.IndexPaths;
import com.javadocassistant.ingestion.index.ManifestStore;
import com.javadocassistant.ingestion.index.SourceHasher;
import com.javadocassistant.ingestion.markdown.DevJavaMarkdownReader;
import com.javadocassistant.ingestion.model.Chunk;
import com.javadocassistant.ingestion.model.ChunkMetadata;
import com.javadocassistant.ingestion.model.SourceDocument;
import com.javadocassistant.ingestion.pdf.PageQualityAnalyzer;
import com.javadocassistant.ingestion.pdf.PdfBookReader;
import com.javadocassistant.ingestion.report.IngestionReport;
import com.javadocassistant.ingestion.report.IngestionReportPrinter;
import com.javadocassistant.ingestion.report.SourceReport;
import dev.langchain4j.model.embedding.EmbeddingModel;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

/**
 * Orchestre l'ingestion : lecture et nettoyage des sources, découpage, embeddings,
 * sauvegarde de l'index, du manifeste et des chunks, puis résumé.
 * L'index n'est reconstruit que si le manifeste montre un changement (ou si on le force).
 */
@Service
public class IngestionService {

    /** À incrémenter quand le traitement des sources change, pour forcer la reconstruction. */
    static final int PIPELINE_VERSION = 1;
    private static final int SAMPLE_SIZE = 3;
    private static final int READER_THREADS = 4;
    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final AssistantProperties.Ingestion settings;
    private final CorpusLayout corpus;
    private final IndexPaths paths;
    private final EmbeddingModel embeddingModel;

    @Autowired
    public IngestionService(AssistantProperties properties, @Lazy EmbeddingModel embeddingModel) {
        this(properties.ingestion(), new CorpusLayout(Path.of(properties.corpus().path())),
                IndexPaths.forEmbeddingsFile(Path.of(properties.index().path())), embeddingModel);
    }

    IngestionService(AssistantProperties.Ingestion settings, CorpusLayout corpus, IndexPaths paths,
            EmbeddingModel embeddingModel) {
        this.settings = settings;
        this.corpus = corpus;
        this.paths = paths;
        this.embeddingModel = embeddingModel;
    }

    public IngestionReport run() throws IOException {
        long start = System.nanoTime();
        var manifest = currentManifest();
        var previous = new ManifestStore(paths.manifest()).load();
        if (!settings.forceRebuild() && Files.isRegularFile(paths.embeddings())
                && previous.map(manifest::hasSameInputsAs).orElse(false)) {
            log.info("Index à jour (construit le {}, {} chunks) : rien à reconstruire. Dernier résumé : {}",
                    previous.get().createdAt(), previous.get().chunkCount(), paths.report());
            return IngestionReport.upToDate(Duration.ofNanos(System.nanoTime() - start));
        }

        var chunker = new StructuredChunker(manifest.chunking());
        var sourceReports = new ArrayList<SourceReport>();
        var allChunks = new ArrayList<Chunk>();
        for (SourceResult result : readAllSources(chunker)) {
            sourceReports.add(result.report());
            allChunks.addAll(result.chunks());
        }
        if (allChunks.isEmpty()) {
            throw new IllegalStateException("Aucun chunk produit : vérifiez le dossier du corpus " + corpus.root());
        }

        new ChunksJsonlWriter().write(paths.chunks(), allChunks);
        var store = new EmbeddingIndexer(embeddingModel, settings.embeddingBatchSize()).index(allChunks);
        Files.createDirectories(paths.embeddings().toAbsolutePath().getParent());
        store.serializeToFile(paths.embeddings());
        new ManifestStore(paths.manifest()).save(manifest.withResult(Instant.now(), allChunks.size()));

        var report = new IngestionReport(true, sourceReports, randomSamples(allChunks),
                Duration.ofNanos(System.nanoTime() - start));
        var summary = new IngestionReportPrinter().format(report);
        Files.writeString(paths.report(), summary);
        log.info("Index construit : {} ({} chunks)\n{}", paths.embeddings(), allChunks.size(), summary);
        return report;
    }

    private IndexManifest currentManifest() throws IOException {
        var hashes = SourceHasher.hashAll(corpus.root(), corpus.allSourceFiles());
        return new IndexManifest(PIPELINE_VERSION, EmbeddingConfig.MODEL_NAME, EmbeddingConfig.DIMENSION,
                ChunkingParameters.from(settings), settings.maxUnreadableRatio(), hashes, null, 0);
    }

    /** Lit et découpe les sources en parallèle (une tâche par livre, une pour chaque documentation). */
    private List<SourceResult> readAllSources(StructuredChunker chunker) throws IOException {
        var tasks = new ArrayList<Callable<SourceResult>>();
        var pdfReader = new PdfBookReader(new PageQualityAnalyzer(settings.maxUnreadableRatio()), settings.bookTitles());
        for (Path book : corpus.books()) {
            tasks.add(() -> process(() -> pdfReader.read(book), chunker));
        }
        corpus.styleGuide().ifPresentOrElse(
                file -> tasks.add(() -> process(() -> new StyleGuideHtmlReader().read(file), chunker)),
                () -> log.warn("Style guide absent de {}", corpus.root()));
        corpus.devJavaLearnDirectory().ifPresentOrElse(
                directory -> tasks.add(() -> process(() -> new DevJavaMarkdownReader().read(directory), chunker)),
                () -> log.warn("Tutoriels dev.java absents de {}", corpus.root()));

        try (var executor = Executors.newFixedThreadPool(READER_THREADS)) {
            var results = new ArrayList<SourceResult>();
            for (Future<SourceResult> future : executor.invokeAll(tasks)) {
                results.add(future.get());
            }
            return results;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Ingestion interrompue", interrupted);
        } catch (ExecutionException failure) {
            if (failure.getCause() instanceof IOException io) {
                throw io;
            }
            throw new IllegalStateException("Échec de lecture d'une source", failure.getCause());
        }
    }

    private SourceResult process(SourceLoader loader, StructuredChunker chunker) throws IOException {
        long start = System.nanoTime();
        SourceDocument document = loader.load();
        var chunks = chunker.chunk(document.sections());
        var report = SourceReport.of(document, chunks, Duration.ofNanos(System.nanoTime() - start));
        if (report.unitLabel().equals("pages")) {
            log.info("{} : {} pages lues, {} gardées, {} écartées (illisibles) -> {} chunks",
                    document.sourceId(), document.unitsRead(), document.unitsRead() - document.unitsDiscarded(),
                    document.unitsDiscarded(), chunks.size());
        } else {
            log.info("{} : {} fichiers lus -> {} chunks", document.sourceId(), document.unitsRead(), chunks.size());
        }
        return new SourceResult(report, chunks);
    }

    private static List<ChunkMetadata> randomSamples(List<Chunk> chunks) {
        var shuffled = new ArrayList<>(chunks);
        Collections.shuffle(shuffled);
        return shuffled.stream().limit(SAMPLE_SIZE).map(Chunk::metadata).toList();
    }

    @FunctionalInterface
    private interface SourceLoader {
        SourceDocument load() throws IOException;
    }

    private record SourceResult(SourceReport report, List<Chunk> chunks) {
    }
}
