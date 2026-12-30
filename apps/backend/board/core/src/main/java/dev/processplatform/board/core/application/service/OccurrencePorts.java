package dev.processplatform.board.core.application.service;

import java.util.Objects;

import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CapacityWaits;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.StartOccurrences;

/** As portas que a criação do cartão de uma ocorrência lê ou grava. */
public record OccurrencePorts(Boards boards, Columns columns, Cards cards,
    Bindings bindings, CapacityWaits waits, StartOccurrences occurrences,
    DeletedWorkspaces deletedWorkspaces) {

  public OccurrencePorts(Boards boards, Columns columns, Cards cards,
      Bindings bindings, CapacityWaits waits, StartOccurrences occurrences) {
    this(boards, columns, cards, bindings, waits, occurrences,
        DeletedWorkspaces.none());
  }

  public OccurrencePorts {
    Objects.requireNonNull(boards, "boards");
    Objects.requireNonNull(columns, "columns");
    Objects.requireNonNull(cards, "cards");
    Objects.requireNonNull(bindings, "bindings");
    Objects.requireNonNull(waits, "waits");
    Objects.requireNonNull(occurrences, "occurrences");
    Objects.requireNonNull(deletedWorkspaces, "deletedWorkspaces");
  }
}
