package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.WipLimit;

/**
 * NOTE: sem limite de cartões, {@code wip} é nulo. {@code cardCount} conta os
 * cartões não arquivados da coluna, e {@code revision} é a mesma do
 * {@code ETag} que a coluna devolve ao ser criada ou alterada.
 */
public record ColumnResponse(String id, String name,
    @Schema(nullable = true) WipResponse wip,
    boolean hidden, boolean locked, int cardCount, long revision) {

  public record WipResponse(int limit, boolean strict) {
  }

  static ColumnResponse of(Column column) {
    WipResponse wip = column.wip()
        .map(ColumnResponse::wipOf).orElse(null);
    return new ColumnResponse(column.id().value(), column.name(), wip,
        column.hidden(), column.locked(), column.occupancy(),
        column.revision().value());
  }

  private static WipResponse wipOf(WipLimit limit) {
    return new WipResponse(limit.max(), limit.strict());
  }
}
