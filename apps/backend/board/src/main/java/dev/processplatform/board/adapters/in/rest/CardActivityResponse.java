package dev.processplatform.board.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.domain.port.out.CardActivities;

/**
 * Uma página do histórico do cartão, do registro mais recente ao mais antigo;
 * o {@code nextCursor} pede a seguinte e é {@code null} na última.
 */
public record CardActivityResponse(List<ActivityEntryResponse> items,
    @Schema(nullable = true) String nextCursor) {

  static CardActivityResponse of(CardActivities.Results results) {
    return new CardActivityResponse(
        results.entries().stream().map(ActivityEntryResponse::of).toList(),
        results.nextCursor());
  }
}
