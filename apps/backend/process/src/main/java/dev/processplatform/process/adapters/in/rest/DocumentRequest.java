package dev.processplatform.process.adapters.in.rest;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.validation.constraints.NotNull;

/** O documento do editor, no corpo do rascunho e da validação. */
public record DocumentRequest(@NotNull JsonNode document) {
}
