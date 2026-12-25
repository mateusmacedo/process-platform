package dev.processplatform.process.adapters.in.rest;

import java.util.Map;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.core.domain.model.Partner;

/**
 * O parceiro como as rotas de parceiro o devolvem.
 *
 * <p>
 * NOTE: {@code type} é {@code entity} (empresa) ou {@code role} (papel);
 * {@code description} é nula quando não há; {@code extensionElements} vem
 * vazio quando não há extensão; {@code revision} é a revisão gravada.
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record PartnerResponse(String partnerId, String workspaceId,
    String type, String name, @Schema(nullable = true) String description,
    Map<String, Object> extensionElements, String createdAt, String updatedAt,
    long revision) {

  static PartnerResponse of(Partner partner) {
    return new PartnerResponse(partner.id().value(),
        partner.workspace().value(), partner.type().value(), partner.name(),
        partner.description(), partner.extensions().values(),
        partner.createdAt().toString(), partner.updatedAt().toString(),
        partner.revision());
  }
}
