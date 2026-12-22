package dev.processplatform.board.adapters.in.rest;

import java.util.List;

import dev.processplatform.board.core.domain.port.out.Changes;

/**
 * Uma página do registro de mudanças do workspace, em ordem: o
 * {@code cursor} é a posição da última mudança lida (o mesmo {@code after}
 * quando não há nenhuma) e pede a página seguinte, e {@code hasMore} diz se
 * já há mudança depois dela.
 */
public record ChangesResponse(List<ChangeEntryResponse> items, String cursor,
    boolean hasMore) {

  static ChangesResponse of(Changes.Page result) {
    return new ChangesResponse(
        result.changes().stream().map(ChangeEntryResponse::of).toList(),
        result.cursor(), result.hasMore());
  }
}
