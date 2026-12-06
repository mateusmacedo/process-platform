package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.domain.port.out.CardActivities;
import java.util.List;

/**
 * Uma página do histórico do cartão, do registro mais recente ao mais antigo;
 * o {@code nextCursor} pede a seguinte e é {@code null} na última.
 */
public record CardActivityResponse(List<ActivityEntryResponse> items,
    String nextCursor) {

  static CardActivityResponse of(CardActivities.Results results) {
    return new CardActivityResponse(
        results.entries().stream().map(ActivityEntryResponse::of).toList(),
        results.nextCursor());
  }
}
