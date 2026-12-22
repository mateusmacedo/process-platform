package dev.processplatform.process.adapters.in.rest;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.validation.constraints.NotNull;

/** O processo novo: nome, descrição opcional e o documento do rascunho. */
public record CreateProcessRequest(String name, String description,
    @NotNull JsonNode document) {
}
