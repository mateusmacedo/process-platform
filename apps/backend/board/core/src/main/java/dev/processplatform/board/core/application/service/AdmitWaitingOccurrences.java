package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.WorkspaceStatusNotices;
import io.smallrye.mutiny.Uni;

/**
 * Cria os cartões das ocorrências que esperavam a vaga que um fato do
 * {@code board} abriu, depois dos cartões que esperavam por um marco
 * ({@link AdmitCapacityWaits}).
 *
 * <p>
 * NOTE: a coluna disputada depois das tentativas falha com {@code conflict},
 * e quem chamou decide; o reconciliador tenta de novo a cada minuto.
 */
public final class AdmitWaitingOccurrences {

  private final OccurrencePorts ports;
  private final OccurrenceAdmission admission;
  private final WorkspaceStatusNotices notices;

  public AdmitWaitingOccurrences(OccurrencePorts ports, Supplier<CardId> ids,
      Clock clock, WorkspaceStatusNotices notices) {
    this.notices = Objects.requireNonNull(notices, "notices");
    this.ports = Objects.requireNonNull(ports, "ports");
    this.admission = new OccurrenceAdmission(ports, ids, clock);
  }

  public Uni<List<OccurrenceOutcome>> execute(
      AdmitCapacityWaits.Command command) {
    Objects.requireNonNull(command, "command");
    WorkspaceId workspace = command.workspace();
    if (command.board().isPresent()) {
      return admittedIn(command, command.board().get());
    }
    return ports.cards().find(workspace, command.card().orElseThrow())
        .flatMap(card -> {
          if (card == null) {
            return Uni.createFrom().item(List.of());
          }
          return admittedIn(command, card.board());
        });
  }

  private Uni<List<OccurrenceOutcome>> admittedIn(
      AdmitCapacityWaits.Command command, BoardId board) {
    return admission
        .admit(
            new OccurrenceAdmission.QueueOf(command.workspace(), board,
                command.column()),
            new WorkspaceRound(ports.deletedWorkspaces(), notices))
        .onFailure(MarkUnreadable.class).recoverWithItem(failure -> {
          MarkUnreadable unreadable = (MarkUnreadable) failure;
          unreadable.tell(notices);
          return List.of(unreadable.outcome());
        });
  }
}
