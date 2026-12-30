package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.EventStartRequest;
import dev.processplatform.board.core.domain.model.OccurrenceRefusal;
import dev.processplatform.board.core.domain.model.OccurrenceWait;
import dev.processplatform.board.core.domain.model.WipAdmission;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.StartOccurrences;
import io.smallrye.mutiny.Uni;

/**
 * A saída da fila das ocorrências que esperam vaga numa coluna: enquanto ela
 * tem vaga e nenhum cartão espera por um marco, a mais antiga vira cartão, uma
 * por transação, sobre a revisão da coluna.
 *
 * <p>
 * NOTE: a ocorrência segue a versão do vínculo que a aceitou, mesmo que outra
 * já esteja em uso. Ela sai recusada quando o vínculo deixa o quadro ou quando
 * a coluna dela saiu ou está travada, e sai sem mais nada quando o quadro não
 * existe mais. Cada passagem para na coluna cheia, na fila vazia ou depois de
 * {@link #MOST_PER_PASS} ocorrências.
 */
final class OccurrenceAdmission {

  static final int MOST_PER_PASS = 10;
  static final String BOARD_NOT_FOUND = "board not found";
  private static final String BUSY = "O quadro recebeu outras mudanças ao"
      + " mesmo tempo.";

  /** A coluna cuja fila anda, no quadro e no workspace dela. */
  record QueueOf(WorkspaceId workspace, BoardId board, ColumnId column) {
  }

  private final OccurrencePorts ports;
  private final Supplier<CardId> ids;
  private final Clock clock;

  OccurrenceAdmission(OccurrencePorts ports, Supplier<CardId> ids,
      Clock clock) {
    this.ports = Objects.requireNonNull(ports, "ports");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  Uni<List<OccurrenceOutcome>> admit(QueueOf queue) {
    return next(queue, List.of());
  }

  private Uni<List<OccurrenceOutcome>> next(QueueOf queue,
      List<OccurrenceOutcome> done) {
    if (done.size() == MOST_PER_PASS) {
      return Uni.createFrom().item(done);
    }
    WriteSubject subject = WriteSubject.ofBoard(queue.workspace(),
        queue.board());
    return WriteAttempts
        .<Optional<OccurrenceOutcome>>retrying(ports.cards(), subject,
            () -> oldestOf(queue), BUSY)
        .flatMap(outcome -> {
          if (outcome.isEmpty()) {
            return Uni.createFrom().item(done);
          }
          List<OccurrenceOutcome> all = new ArrayList<>(done);
          all.add(outcome.get());
          if (outcome.get().unanswered().isPresent()) {
            return Uni.createFrom().item(List.copyOf(all));
          }
          return next(queue, List.copyOf(all));
        });
  }

  private Uni<Optional<OccurrenceOutcome>> oldestOf(QueueOf queue) {
    return ports.occurrences()
        .oldest(queue.workspace(), queue.board(), queue.column())
        .flatMap(oldest -> {
          if (oldest == null) {
            return nothing();
          }
          return situationOf(queue.workspace())
              .flatMap(deleted -> decided(queue, oldest, deleted))
              .onFailure(WorkspaceStatusUnanswered.class)
              .recoverWithItem(failure -> unanswered(queue.workspace(), oldest,
                  (WorkspaceStatusUnanswered) failure));
        });
  }

  private Uni<Optional<OccurrenceOutcome>> decided(QueueOf queue,
      OccurrenceWait oldest, Optional<Boolean> deleted) {
    if (deleted.isEmpty()) {
      return nothing();
    }
    if (deleted.get().booleanValue()) {
      return dropped(queue.workspace(), oldest, Handling.WORKSPACE_DELETED);
    }
    return ports.waits()
        .oldest(queue.workspace(), queue.board(), queue.column())
        .flatMap(card -> card == null
            ? entered(queue.workspace(), oldest)
            : nothing());
  }

  /** A espera fica na fila, para o reconciliador. */
  private static Optional<OccurrenceOutcome> unanswered(WorkspaceId workspace,
      OccurrenceWait wait, WorkspaceStatusUnanswered failure) {
    return Optional.of(new OccurrenceOutcome(workspace, wait,
        Handling.ignored(Handling.STATUS_UNANSWERED), Optional.of(failure)));
  }

  /** Vazio quando a marca do workspace não pôde ser lida. */
  private Uni<Optional<Boolean>> situationOf(WorkspaceId workspace) {
    return ports.deletedWorkspaces().contains(workspace).map(Optional::of)
        .onFailure(
            failure -> !(failure instanceof WorkspaceStatusUnanswered))
        .recoverWithItem(Optional.empty());
  }

  private Uni<Optional<OccurrenceOutcome>> entered(WorkspaceId workspace,
      OccurrenceWait wait) {
    EventStartRequest request = wait.request();
    return ports.boards().find(workspace, request.board()).flatMap(board -> {
      if (board == null) {
        return dropped(workspace, wait, BOARD_NOT_FOUND);
      }
      return acceptedBy(workspace, request).flatMap(binding -> {
        if (binding == null) {
          return refused(workspace, wait, OccurrenceRefusal.BINDING_REMOVED);
        }
        return read(workspace, wait, board, binding);
      });
    });
  }

  /**
   * A versão do vínculo que aceitou a ocorrência; nula quando ele não está
   * mais no quadro.
   */
  private Uni<BoardBindingVersion> acceptedBy(WorkspaceId workspace,
      EventStartRequest request) {
    return ports.bindings().head(workspace, request.board(), request.key())
        .flatMap(head -> {
          if (head == null || !head.active()) {
            return Uni.createFrom().nullItem();
          }
          if (head.version() == request.bindingVersion()) {
            return Uni.createFrom().item(head);
          }
          return ports.bindings().version(workspace, request.board(),
              request.key(), request.bindingVersion());
        });
  }

  private Uni<Optional<OccurrenceOutcome>> read(WorkspaceId workspace,
      OccurrenceWait wait, Board board, BoardBindingVersion binding) {
    return ports.columns().of(workspace, board.id()).map(BoardColumns::new)
        .flatMap(columns -> {
          OccurrenceBirth.Reading reading = new OccurrenceBirth.Reading(board,
              columns, binding);
          Optional<OccurrenceRefusal> refusal = reading.refusal();
          if (refusal.isPresent()) {
            return refused(workspace, wait, refusal.get());
          }
          boolean room = reading.column()
              .filter(Column::hasRoomUnderStrictLimit).isPresent();
          return room ? created(workspace, wait, reading) : nothing();
        });
  }

  private Uni<Optional<OccurrenceOutcome>> created(WorkspaceId workspace,
      OccurrenceWait wait, OccurrenceBirth.Reading reading) {
    CardId id = ids.get();
    CommandContext context = OccurrenceContexts.admission(wait);
    Authorship by = new Authorship(workspace, context.actor(),
        clock.instant());
    return WriteAttempts.stale(ports.occurrences().create(
        OccurrenceBirth.of(reading, wait.request(), id,
            WipAdmission.WITHIN_LIMIT, context, by),
        Optional.of(wait), context))
        .flatMap(first -> once(workspace, wait, first,
            CreateCardForEventStart.createdAs(id)));
  }

  private Uni<Optional<OccurrenceOutcome>> refused(WorkspaceId workspace,
      OccurrenceWait wait, OccurrenceRefusal reason) {
    EventStartRequest request = wait.request();
    return WriteAttempts.stale(ports.occurrences().refuse(workspace,
        new StartOccurrences.Refused(request.board(), request.key(), reason,
            clock.instant(), Optional.of(wait)),
        OccurrenceContexts.admission(wait)))
        .flatMap(first -> once(workspace, wait, first,
            Handling.refused(reason.code())));
  }

  /**
   * WHY: a ocorrência que já tem o desfecho e ainda está na fila sairia dela
   * em cada passagem sem nunca sair; tirá-la deixa a fila andar.
   */
  private Uni<Optional<OccurrenceOutcome>> once(WorkspaceId workspace,
      OccurrenceWait wait, Boolean first, Handling handling) {
    if (first.booleanValue()) {
      return Uni.createFrom().item(Optional
          .of(new OccurrenceOutcome(workspace, wait, handling)));
    }
    return dropped(workspace, wait, CreateCardForEventStart.REPEATED);
  }

  private Uni<Optional<OccurrenceOutcome>> dropped(WorkspaceId workspace,
      OccurrenceWait wait, String reason) {
    return ports.occurrences().drop(workspace, wait).replaceWith(Optional
        .of(new OccurrenceOutcome(workspace, wait,
            Handling.ignored(reason))));
  }

  private static Uni<Optional<OccurrenceOutcome>> nothing() {
    return Uni.createFrom().item(Optional.empty());
  }
}
