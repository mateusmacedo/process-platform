package dev.playground.run.worker.adapters.out.rest;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * O que o worker lê da versão publicada no {@code process}: o número, se ela
 * ainda aceita inícios, o nome do processo e o documento do editor.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record VersionDocument(int number, boolean active, String processName,
    JsonNode document) {
}
