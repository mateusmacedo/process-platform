package dev.processplatform.run.worker.adapters.out.rest;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * O que o worker lê da versão publicada no {@code process}: o número, se ela
 * ainda aceita inícios, o nome do processo, o documento do editor e a
 * semântica de execução, que falta ({@code null}) na resposta de um
 * {@code process} anterior a ela (ADR 0043).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record VersionDocument(int number, boolean active, String processName,
    JsonNode document, Integer semantics) {
}
