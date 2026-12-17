package com.shopiqai.knowledge;

import com.shopiqai.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Reads the guides under {@code data/knowledge/<category>/} (recursively), chunks each one, and writes the
 * chunks to the vector store. Each chunk records its category, taken from the top-level folder name.
 *
 * <p>Re-ingesting a document first removes its old chunks, so the operation is idempotent and document ids
 * do not change between runs. Two guides may not share a file name, because the file name is the document id.
 */
@Service
public class KnowledgeIngestionService {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeIngestionService.class);

    public record IngestResult(int documents, int chunks) {}

    private final VectorStore vectorStore;
    private final Path knowledgeDir;

    public KnowledgeIngestionService(VectorStore vectorStore, AppProperties properties) {
        this.vectorStore = vectorStore;
        this.knowledgeDir = Path.of(properties.dataDir()).resolve("knowledge");
    }

    /**
     * @throws IllegalStateException when the folder is missing, a guide is not inside a category folder, or two
     *                               guides share a file name
     */
    public IngestResult ingestAll() {
        if (!Files.isDirectory(knowledgeDir)) {
            throw new IllegalStateException("Knowledge base folder not found: " + knowledgeDir.toAbsolutePath());
        }
        List<Path> files = guideFiles();

        Map<String, Path> byDocId = new HashMap<>();
        for (Path file : files) {
            Path previous = byDocId.putIfAbsent(docIdOf(file), file);
            if (previous != null) {
                throw new IllegalStateException("Knowledge guide names must be unique, but '" + fileName(file)
                        + "' is in both " + relative(previous) + " and " + relative(file));
            }
        }

        int chunkCount = 0;
        for (Path file : files) {
            chunkCount += ingestFile(file);
        }
        log.info("Ingested {} knowledge documents into {} chunks", files.size(), chunkCount);
        return new IngestResult(files.size(), chunkCount);
    }

    private List<Path> guideFiles() {
        try (Stream<Path> stream = Files.walk(knowledgeDir)) {
            List<Path> files = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> fileName(p).endsWith(".md"))
                    .sorted()
                    .toList();
            for (Path file : files) {
                if (knowledgeDir.relativize(file).getNameCount() < 2) {
                    throw new IllegalStateException("Knowledge guide " + relative(file)
                            + " must sit in a category folder, such as knowledge/general/");
                }
            }
            return files;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot list " + knowledgeDir, e);
        }
    }

    private int ingestFile(Path file) {
        String category = knowledgeDir.relativize(file).getName(0).toString();
        String docId = docIdOf(file);
        String markdown;
        try {
            markdown = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + file, e);
        }

        List<KnowledgeChunk> chunks = MarkdownChunker.chunk(category, docId, relative(file), markdown);
        vectorStore.delete(new FilterExpressionBuilder().eq("doc_id", docId).build());

        List<Document> documents = new ArrayList<>();
        for (KnowledgeChunk chunk : chunks) {
            documents.add(new Document(
                    UUID.nameUUIDFromBytes((docId + "#" + chunk.index()).getBytes(StandardCharsets.UTF_8)).toString(),
                    chunk.text(),
                    Map.of(
                            "doc_id", chunk.docId(),
                            "doc_title", chunk.docTitle(),
                            "source_path", chunk.sourcePath(),
                            "section", chunk.section(),
                            "category", chunk.category())));
        }
        if (!documents.isEmpty()) {
            vectorStore.add(documents);
        }
        return documents.size();
    }

    /** The path shown in citations, e.g. {@code knowledge/headphones/faq.md}. */
    private String relative(Path file) {
        return "knowledge/" + knowledgeDir.relativize(file).toString().replace('\\', '/');
    }

    private static String fileName(Path file) {
        return file.getFileName().toString();
    }

    private static String docIdOf(Path file) {
        String name = fileName(file);
        return name.substring(0, name.length() - ".md".length());
    }
}
