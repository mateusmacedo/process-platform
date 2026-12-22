package dev.processplatform.integration.adapters.in.rest;

import java.time.Instant;
import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.integration.core.domain.model.InboundReception;
import dev.processplatform.integration.core.domain.model.ReceptionPage;

/**
 * A página das recepções de uma integração, da mais recente. {@code nextCursor}
 * vem nulo na última página.
 */
public record InboundReceptionsResponse(List<Item> items,
    @Schema(nullable = true) String nextCursor) {

  /**
   * Uma mensagem recebida: o resultado, o motivo, o tipo e o resumo curto, sem o
   * corpo nem o segredo. {@code kind} e {@code summary} são nulos nas recepções
   * gravadas antes desses campos existirem.
   */
  public record Item(@Schema(required = true) Instant receivedAt,
      @Schema(required = true) String senderKey,
      @Schema(required = true) String outcome,
      @Schema(nullable = true) String reason,
      @Schema(nullable = true) String kind,
      @Schema(nullable = true) String summary) {
  }

  static InboundReceptionsResponse of(ReceptionPage page) {
    return new InboundReceptionsResponse(
        page.items().stream().map(InboundReceptionsResponse::itemOf).toList(),
        page.nextCursor());
  }

  private static Item itemOf(InboundReception reception) {
    return new Item(reception.receivedAt(), reception.senderKey(),
        reception.outcome().name(), reception.reason(),
        reception.kind() == null ? null : reception.kind().name(),
        reception.summary());
  }
}
