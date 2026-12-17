package com.shopiqai.knowledge;

/**
 * A retrievable piece of a knowledge-base document.
 *
 * @param category   the folder the guide sits in under {@code data/knowledge}, e.g. {@code headphones}
 * @param docId      stable id derived from the file name, e.g. {@code buying-guide-anc}
 * @param docTitle   the document's level-one heading
 * @param sourcePath path of the file relative to the data directory, used for citations
 * @param section    the level-two heading this chunk sits under
 * @param index      position of the chunk within its document
 */
public record KnowledgeChunk(String category, String docId, String docTitle, String sourcePath, String section,
                             String text, int index) {

    /** The folder name for guides that apply to every category. Always included in category retrieval. */
    public static final String GENERAL = "general";
}
