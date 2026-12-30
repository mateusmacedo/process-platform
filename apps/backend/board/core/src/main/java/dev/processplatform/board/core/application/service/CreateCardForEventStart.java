package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Causation;
import dev.processplatform.board.core.domain.model.ChainGuard;
import dev.processplatform.board.core.domain.model.ChainLink;
import dev.processplatform.board.core.domain.model.Column;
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
 * Cria o cartão de uma ocorrência de um Início por evento (tempo, sinal ou
 * mensagem), na coluna do vínculo, com a execução que o {@code run} escolheu
 * já reservada. A ocorrência tem um desfecho só: o cartão, a espera por uma
 * vaga ou a recusa, cada um com o recibo dela, e a repetição não muda nada.
 *
 * <p>
 * NOTE: na coluna de limite rígido cheia vale a política do vínculo: a que
 * passa do limite cria o cartão assim mesmo, e a que espera põe a ocorrência
 * na fila da coluna, atrás dos cartões que já esperam por um marco. Vale para
 * a versão do vínculo em uso: a de uma versão trocada é recusada.
 *
 * <p>
 * WHY: a recusa conta no vínculo, com o código, e vira
 * {@link Handling#refused}, e não exceção, para a mensagem ser reconhecida sem
 * repetir nem ir para a DLQ. A do vínculo que não existe só sai no resultado,
 * porque não há onde contar.
 */
public final class CreateCardForEventStart {

  static final String REPEATED = "occurrence already handled";
  static final String WAITING = "waiting for a slot";
  static final String BINDING_NOT_FOUND = "binding_not_found";
  private static final String BUSY = "O quadro recebeu outras mudanças ao"
      + " mesmo tempo.";

  /** O pedido, com a profundidade e a automação do envelope que o trouxe. */
  public record Command(Delivery delivery, EventStartRequest request,
      int chainDepth, Optional<String> automationId) {
    public Command {
      Objects.requireNonNull(delivery, "delivery");
      Objects.requireNonNull(request, "request");
      Objects.requireNonNull(automationId, "automationId");
    }

    Causation cause() {
      return new Causation(delivery.eventId().value(),
          delivery.correlationId());
    }

    ChainLink chain() {
      return OccurrenceContexts.chainOf(chainDepth, automationId,
          delivery.eventId().value());
    }
  }

  private final OccurrencePorts ports;
  private final Supplier<CardId> ids;
  private final Clock clock;

  public CreateCardForEventStart(OccurrencePorts ports, Supplier<CardId> ids,
      Clock clock) {
    this.ports = Objects.requireNonNull(ports, "ports");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Handling> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return ports.deletedWorkspaces().contains(command.delivery().workspace())
        .flatMap(deleted -> deleted.booleanValue()
            ? Uni.createFrom()
                .item(Handling.refused(Handling.WORKSPACE_DELETED))
            : arrived(command));
  }

  private Uni<Handling> arrived(Command command) {
    CommandContext context = OccurrenceContexts.arrival(command);
    WriteSubject subject = WriteSubject.ofBoard(command.delivery().workspace(),
        command.request().board()).within(context);
    return WriteAttempts.retrying(ports.cards(), subject,
        () -> attempt(command, context), BUSY);
  }

  private Uni<Handling> attempt(Command command, CommandContext context) {
    WorkspaceId workspace = command.delivery().workspace();
    EventStartRequest request = command.request();
    return ports.bindings().head(workspace, request.board(), request.key())
        .flatMap(head -> {
          if (head == null) {
            return withoutBinding();
          }
          Optional<OccurrenceRefusal> refusal = refusalOf(head, command);
          if (refusal.isPresent()) {
            return refused(command, refusal.get(), context);
          }
          return read(command, head, context);
        });
  }

  private static Optional<OccurrenceRefusal> refusalOf(
      BoardBindingVersion head, Command command) {
    EventStartRequest request = command.request();
    if (!head.active()) {
      return Optional.of(OccurrenceRefusal.BINDING_REMOVED);
    }
    if (head.version() != request.bindingVersion()) {
      return Optional.of(OccurrenceRefusal.BINDING_VERSION_REPLACED);
    }
    if (!head.waitsFor(request.occurrence().start().nodeId())) {
      return Optional.of(OccurrenceRefusal.START_NOT_IN_BINDING);
    }
    if (ChainGuard.isBeyondLimit(command.chainDepth())) {
      return Optional.of(OccurrenceRefusal.CHAIN_LIMIT);
    }
    return Optional.empty();
  }

  private Uni<Handling> read(Command command, BoardBindingVersion head,
      CommandContext context) {
    WorkspaceId workspace = command.delivery().workspace();
    BoardId id = command.request().board();
    return ports.boards().find(workspace, id).flatMap(board -> {
      if (board == null) {
        return withoutBinding();
      }
      return ports.columns().of(workspace, id).map(BoardColumns::new)
          .flatMap(columns -> placed(command,
              new OccurrenceBirth.Reading(board, columns, head), context));
    });
  }

  private Uni<Handling> placed(Command command,
      OccurrenceBirth.Reading reading, CommandContext context) {
    Optional<OccurrenceRefusal> refusal = reading.refusal();
    if (refusal.isPresent()) {
      return refused(command, refusal.get(), context);
    }
    if (!reading.binding().terms().waitsAtCapacity()) {
      return created(command, reading, WipAdmission.BEYOND_LIMIT, context);
    }
    Column column = reading.column().orElseThrow();
    return mustWait(command.delivery().workspace(), column)
        .flatMap(full -> {
          if (full.booleanValue()) {
            return held(command, column, context);
          }
          return created(command, reading, WipAdmission.WITHIN_LIMIT,
              context);
        });
  }

  /** A coluna cheia, ou a que tem vaga mas já tem quem espere por ela. */
  private Uni<Boolean> mustWait(WorkspaceId workspace, Column column) {
    if (!column.hasRoomUnderStrictLimit()) {
      return Uni.createFrom().item(true);
    }
    if (!column.hasStrictLimit()) {
      return Uni.createFrom().item(false);
    }
    return ports.waits().oldest(workspace, column.board(), column.id())
        .flatMap(card -> {
          if (card != null) {
            return Uni.createFrom().item(true);
          }
          return ports.occurrences()
              .oldest(workspace, column.board(), column.id())
              .map(Objects::nonNull);
        });
  }

  private Uni<Handling> created(Command command,
      OccurrenceBirth.Reading reading, WipAdmission admission,
      CommandContext context) {
    CardId id = ids.get();
    Authorship by = new Authorship(command.delivery().workspace(),
        context.actor(), clock.instant());
    return WriteAttempts.stale(ports.occurrences().create(
        OccurrenceBirth.of(reading, command.request(), id, admission,
            context, by),
        Optional.empty(), context))
        .map(first -> once(first, createdAs(id)));
  }

  private Uni<Handling> held(Command command, Column column,
      CommandContext context) {
    OccurrenceWait wait = new OccurrenceWait(command.request(), column.id(),
        clock.instant(), command.cause(), command.chain());
    return WriteAttempts.stale(ports.occurrences()
        .hold(command.delivery().workspace(), wait, column, context))
        .map(first -> once(first, Handling.applied(WAITING)));
  }

  private Uni<Handling> refused(Command command, OccurrenceRefusal reason,
      CommandContext context) {
    EventStartRequest request = command.request();
    return WriteAttempts.stale(ports.occurrences().refuse(
        command.delivery().workspace(),
        new StartOccurrences.Refused(request.board(), request.key(), reason,
            clock.instant(), Optional.empty()),
        context)).map(first -> once(first, Handling.refused(reason.code())));
  }

  static Handling createdAs(CardId id) {
    return Handling.applied("card created cardId=" + id.value());
  }

  /** O desfecho desta gravação, ou a repetição, quando ela não foi a que valeu. */
  private static Handling once(Boolean first, Handling handling) {
    return first.booleanValue() ? handling : Handling.ignored(REPEATED);
  }

  private static Uni<Handling> withoutBinding() {
    return Uni.createFrom().item(Handling.refused(BINDING_NOT_FOUND));
  }
}
