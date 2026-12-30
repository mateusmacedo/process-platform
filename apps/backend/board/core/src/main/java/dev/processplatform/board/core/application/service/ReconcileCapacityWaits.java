package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardCapacityWaits;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CapacityWaits;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * O reconciliador das esperas por vaga (ADR 0042), acionado pela agenda a
 * cada minuto: lê todas as esperas na fila, passa a admissão nas colunas
 * delas, o que recupera o aviso de vaga perdido, e vence a de prazo passado
 * que não entrou. O processo segue esperando até a nova tentativa ou o fim.
 *
 * <p>
 * NOTE: cada execução recomeça do início e trabalha em até
 * {@link #MOST_COLUMNS} colunas, a da espera mais antiga primeiro, e em até
 * {@link #MOST_EXPIRIES} vencimentos, o prazo mais antigo primeiro; o resto
 * conta em {@code deferred} e fica para a seguinte. A falha numa coluna ou
 * numa espera não para as outras e conta em {@code failed}. O cartão que já
 * está na coluna da espera vencida a encerra admitida, em vez de vencê-la.
 */
public final class ReconcileCapacityWaits {

  static final int MOST_COLUMNS = 100;
  static final int MOST_EXPIRIES = 100;
  private static final String BUSY = "O cartão recebeu outras mudanças ao"
      + " mesmo tempo.";
  private static final Comparator<CapacityWaits.Queued> BY_ARRIVAL = Comparator
      .comparing((CapacityWaits.Queued queued) -> queued.capacityWait()
          .since());
  private static final Comparator<CapacityWaits.Queued> BY_DEADLINE = Comparator
      .comparing((CapacityWaits.Queued queued) -> queued.capacityWait()
          .deadline());

  /**
   * O que a execução fez: quantas esperas leu, admitiu, encerrou e venceu,
   * quantas falharam e quantas colunas e vencimentos ficaram para a seguinte,
   * e os workspaces excluídos que ela pulou.
   */
  public record Report(int found, int admitted, int settled, int expired,
      int failed, int deferred, List<WorkspaceId> closed,
      List<WorkspaceStatusUnanswered> unanswered) {

    public Report {
      closed = List.copyOf(closed);
      unanswered = List.copyOf(unanswered);
    }

    public Report(int found, int admitted, int settled, int expired,
        int failed, int deferred) {
      this(found, admitted, settled, expired, failed, deferred, List.of(),
          List.of());
    }
  }

  /** Uma coluna com espera na fila. */
  /**
   * A situação de cada workspace, perguntada uma vez por rodada, para um
   * {@code access} lento não consumir o tempo dela fila a fila.
   */
  private static final class Closures {

    private final DeletedWorkspaces deletedWorkspaces;
    private final Map<WorkspaceId, Uni<Boolean>> asked = new HashMap<>();
    private final Set<WorkspaceId> deleted = new LinkedHashSet<>();

    private final List<WorkspaceStatusUnanswered> unanswered = new ArrayList<>();

    private Closures(DeletedWorkspaces deletedWorkspaces) {
      this.deletedWorkspaces = deletedWorkspaces;
    }

    private Uni<Boolean> contains(WorkspaceId workspace) {
      return asked.computeIfAbsent(workspace, this::ask);
    }

    private Uni<Boolean> ask(WorkspaceId workspace) {
      return deletedWorkspaces.contains(workspace).invoke(found -> {
        if (found.booleanValue()) {
          deleted.add(workspace);
        }
      }).onFailure(WorkspaceStatusUnanswered.class)
          .invoke(failure -> unanswered
              .add((WorkspaceStatusUnanswered) failure))
          .memoize().indefinitely();
    }

    private List<WorkspaceId> found() {
      return List.copyOf(deleted);
    }

    private List<WorkspaceStatusUnanswered> unanswered() {
      return List.copyOf(unanswered);
    }
  }

  private record QueueOf(WorkspaceId workspace, BoardId board,
      ColumnId column) {
  }

  /** O que o vencimento fez com uma espera. */
  private enum Expiry {
    EXPIRED,
    ADMITTED,
    SKIPPED,
    FAILED
  }

  private final Boards boards;
  private final Cards cards;
  private final CapacityWaits waits;
  private final CapacityAdmission admission;
  private final Clock clock;
  private final DeletedWorkspaces deletedWorkspaces;

  public ReconcileCapacityWaits(Boards boards, Columns columns, Cards cards,
      CapacityWaits waits, Clock clock) {
    this(boards, columns, cards, waits, clock,
        DeletedWorkspaces.none());
  }

  public ReconcileCapacityWaits(Boards boards, Columns columns, Cards cards,
      CapacityWaits waits, Clock clock,
      DeletedWorkspaces deletedWorkspaces) {
    this.deletedWorkspaces = Objects.requireNonNull(deletedWorkspaces,
        "deletedWorkspaces");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.waits = Objects.requireNonNull(waits, "waits");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.admission = new CapacityAdmission(columns, cards, waits, clock);
  }

  public Uni<Report> execute() {
    return waits.all().flatMap(found -> {
      List<QueueOf> queues = queuesOf(found);
      List<CapacityWaits.Queued> late = overdue(found);
      int deferred = beyond(queues.size(), MOST_COLUMNS)
          + beyond(late.size(), MOST_EXPIRIES);
      Closures closed = new Closures(deletedWorkspaces);
      return admitted(firstOf(queues, MOST_COLUMNS), closed)
          .flatMap(tally -> expired(firstOf(late, MOST_EXPIRIES), closed)
              .map(expiries -> reportOf(found.size(), tally, expiries,
                  deferred, closed)));
    });
  }

  private static List<QueueOf> queuesOf(List<CapacityWaits.Queued> found) {
    List<CapacityWaits.Queued> byArrival = new ArrayList<>(found);
    byArrival.sort(BY_ARRIVAL);
    Set<QueueOf> queues = new LinkedHashSet<>();
    for (CapacityWaits.Queued queued : byArrival) {
      queues.add(new QueueOf(queued.workspace(), queued.board(),
          queued.capacityWait().column()));
    }
    return List.copyOf(queues);
  }

  private List<CapacityWaits.Queued> overdue(
      List<CapacityWaits.Queued> found) {
    Instant now = clock.instant();
    List<CapacityWaits.Queued> late = new ArrayList<>();
    for (CapacityWaits.Queued queued : found) {
      if (queued.capacityWait().isOverdueAt(now)) {
        late.add(queued);
      }
    }
    late.sort(BY_DEADLINE);
    return late;
  }

  private static <T> List<T> firstOf(List<T> all, int most) {
    return all.subList(0, Math.min(most, all.size()));
  }

  private static int beyond(int size, int most) {
    return Math.max(0, size - most);
  }

  private Uni<CapacityAdmission.Tally> admitted(List<QueueOf> queues,
      Closures closed) {
    return Multi.createFrom().iterable(queues).onItem()
        .transformToUniAndConcatenate(queue -> admittedIn(queue, closed))
        .collect().asList()
        .map(tallies -> {
          CapacityAdmission.Tally total = CapacityAdmission.Tally.none();
          for (CapacityAdmission.Tally tally : tallies) {
            total = total.plus(tally);
          }
          return total;
        });
  }

  private Uni<CapacityAdmission.Tally> admittedIn(QueueOf queue,
      Closures closed) {
    return closed.contains(queue.workspace())
        .flatMap(deleted -> deleted.booleanValue()
            ? Uni.createFrom().item(CapacityAdmission.Tally.none())
            : admittedLive(queue))
        .onFailure().recoverWithItem(CapacityAdmission.Tally::failure);
  }

  private Uni<CapacityAdmission.Tally> admittedLive(QueueOf queue) {
    return boards.find(queue.workspace(), queue.board()).flatMap(board -> {
      if (board == null) {
        return Uni.createFrom().item(CapacityAdmission.Tally.none());
      }
      return admission.admit(queue.workspace(), board, queue.column());
    });
  }

  private Uni<List<Expiry>> expired(List<CapacityWaits.Queued> late,
      Closures closed) {
    return Multi.createFrom().iterable(late).onItem()
        .transformToUniAndConcatenate(queued -> expiredOne(queued, closed))
        .collect().asList();
  }

  private Uni<Expiry> expiredOne(CapacityWaits.Queued queued,
      Closures closed) {
    return closed.contains(queued.workspace())
        .flatMap(deleted -> deleted.booleanValue()
            ? Uni.createFrom().item(Expiry.SKIPPED)
            : expiredLive(queued))
        .onFailure().recoverWithItem(Expiry.FAILED);
  }

  private Uni<Expiry> expiredLive(CapacityWaits.Queued queued) {
    CapacityWait wait = queued.capacityWait();
    WriteSubject subject = WriteSubject.ofCard(queued.workspace(), wait.card())
        .within(WaitContexts.of(WaitContexts.EXPIRY, wait));
    return WriteAttempts
        .retrying(cards, subject, () -> expiry(queued), BUSY).onFailure()
        .recoverWithItem(Expiry.FAILED);
  }

  /**
   * Vence a espera que o cartão ainda tem, ou a encerra admitida quando ele
   * já está na coluna dela; a que ele já não tem (entrou, acabou ou voltou à
   * fila) só sai da fila, quando ainda está lá.
   */
  private Uni<Expiry> expiry(CapacityWaits.Queued queued) {
    CapacityWait wait = queued.capacityWait();
    WorkspaceId workspace = queued.workspace();
    return cards.find(workspace, wait.card()).flatMap(card -> {
      Optional<CapacityWait> current = card == null
          ? Optional.empty()
          : card.capacityWait().filter(wait::isSameEntry);
      if (current.isEmpty()) {
        return waits.drop(workspace, queued.board(), wait)
            .replaceWith(Expiry.SKIPPED);
      }
      return admission.arrived(workspace, card).flatMap(tally -> {
        if (!tally.isEmpty()) {
          return Uni.createFrom().item(Expiry.ADMITTED);
        }
        return expiredNow(workspace, card, current.get());
      });
    });
  }

  private Uni<Expiry> expiredNow(WorkspaceId workspace, Card card,
      CapacityWait wait) {
    Authorship by = new Authorship(workspace, Actor.system(),
        clock.instant());
    Change<Card> change = CardCapacityWaits.expire(card, by);
    return WriteAttempts
        .stale(waits.save(workspace, change, Optional.of(wait),
            Optional.empty(), WaitContexts.of(WaitContexts.EXPIRY, wait)))
        .replaceWith(Expiry.EXPIRED);
  }

  private static Report reportOf(int found, CapacityAdmission.Tally tally,
      List<Expiry> expiries, int deferred,
      Closures closed) {
    int admittedCount = tally.admitted();
    int expiredCount = 0;
    int failed = tally.failed();
    for (Expiry expiry : expiries) {
      if (expiry == Expiry.EXPIRED) {
        expiredCount++;
      }
      if (expiry == Expiry.ADMITTED) {
        admittedCount++;
      }
      if (expiry == Expiry.FAILED) {
        failed++;
      }
    }
    return new Report(found, admittedCount, tally.settled(), expiredCount,
        failed, deferred, closed.found(), closed.unanswered());
  }
}
