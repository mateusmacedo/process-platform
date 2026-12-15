package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.application.service.ListChanges;
import java.util.List;

/**
 * Uma página do registro de mudanças do workspace, em ordem: o
 * {@code cursor} é a posição da última mudança lida (o mesmo {@code after}
 * quando não há nenhuma) e pede a página seguinte, e {@code hasMore} diz se
 * já há mudança depois dela.
 */
public record ChangesResponse(List<ChangeEntryResponse> items, String cursor,
    boolean hasMore) {

  static ChangesResponse of(ListChanges.Result result) {
    return new ChangesResponse(
        result.changes().stream().map(ChangeEntryResponse::of).toList(),
        result.cursor(), result.hasMore());
  }
}
