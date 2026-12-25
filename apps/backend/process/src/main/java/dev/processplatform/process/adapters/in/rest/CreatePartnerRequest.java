package dev.processplatform.process.adapters.in.rest;

import java.util.Map;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * O parceiro novo: tipo ({@code entity}, a empresa, ou {@code role}, o papel),
 * nome, descrição opcional e valores de extensão opcionais, um objeto livre
 * que volta igual na leitura.
 */
public record CreatePartnerRequest(String type, String name,
    @Schema(nullable = true) String description,
    @Schema(nullable = true) Map<String, Object> extensionElements) {
}
