package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.port.out.StartOccurrences;
import dev.processplatform.board.core.domain.port.out.WorkspaceStatusNotices;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * O reconciliador das ocorrências que esperam vaga, acionado pela agenda
 * depois do dos cartões ({@link ReconcileCapacityWaits}): passa a saída da
 * fila em cada coluna com ocorrência na espera, o que recupera o aviso de vaga
 * perdido.
 *
 * <p>
 * NOTE: cada execução trabalha em até {@link #MOST_COLUMNS} colunas, a da
 * ocorrência mais antiga primeiro; o resto conta em {@code deferred} e fica
 * para a seguinte. A falha numa coluna não para as outras e conta em
 * {@code failed}, sem o desfecho do que já tinha saído dela. A ocorrência não
 * tem prazo: ela espera até haver vaga ou até o vínculo sair do quadro.
 */
public final class ReconcileWaitingOccurrences {

  static final int MOST_COLUMNS = 100;
  private static final Comparator<StartOccurrences.Queued> BY_ARRIVAL = Comparator
      .comparing((StartOccurrences.Queued queued) -> queued.waiting().since());

  /**
   * O que a execução fez: quantas ocorrências leu, o desfecho de cada uma que
   * saiu da fila e quantas colunas falharam ou ficaram para a seguinte.
   */
  public record Report(int found, List<OccurrenceOutcome> outcomes,
      int failed, int deferred) {
    public Report {
      outcomes = List.copyOf(outcomes);
    }
  }

  /** O que a passagem numa coluna fez, e se ela falhou. */
  private record Pass(List<OccurrenceOutcome> outcomes, boolean failed) {
  }

  private final StartOccurrences occurrences;
  private final OccurrenceAdmission admission;
  private final DeletedWorkspaces deletedWorkspaces;
  private final WorkspaceStatusNotices notices;

  public ReconcileWaitingOccurrences(OccurrencePorts ports,
      Supplier<CardId> ids, Clock clock, WorkspaceStatusNotices notices) {
    this.notices = Objects.requireNonNull(notices, "notices");
    this.occurrences = Objects.requireNonNull(ports, "ports").occurrences();
    this.admission = new OccurrenceAdmission(ports, ids, clock);
    this.deletedWorkspaces = ports.deletedWorkspaces();
  }

  public Uni<Report> execute() {
    return occurrences.all().flatMap(found -> {
      List<OccurrenceAdmission.QueueOf> queues = queuesOf(found);
      int taken = Math.min(queues.size(), MOST_COLUMNS);
      WorkspaceRound round = new WorkspaceRound(deletedWorkspaces, notices);
      return Multi.createFrom().iterable(queues.subList(0, taken)).onItem()
          .transformToUniAndConcatenate(queue -> passed(queue, round))
          .collect().asList()
          .map(passes -> reportOf(found.size(), passes,
              queues.size() - taken));
    });
  }

  private static List<OccurrenceAdmission.QueueOf> queuesOf(
      List<StartOccurrences.Queued> found) {
    List<StartOccurrences.Queued> byArrival = new ArrayList<>(found);
    byArrival.sort(BY_ARRIVAL);
    Set<OccurrenceAdmission.QueueOf> queues = new LinkedHashSet<>();
    for (StartOccurrences.Queued queued : byArrival) {
      queues.add(new OccurrenceAdmission.QueueOf(queued.workspace(),
          queued.waiting().request().board(), queued.waiting().column()));
    }
    return List.copyOf(queues);
  }

  private Uni<Pass> passed(OccurrenceAdmission.QueueOf queue,
      WorkspaceRound round) {
    return admission.admit(queue, round)
        .map(outcomes -> new Pass(outcomes, false)).onFailure()
        .invoke(failure -> {
          if (failure instanceof MarkUnreadable unreadable) {
            unreadable.tell(notices);
          }
        }).onFailure().recoverWithItem(new Pass(List.of(), true));
  }

  private static Report reportOf(int found, List<Pass> passes, int deferred) {
    List<OccurrenceOutcome> outcomes = new ArrayList<>();
    int failed = 0;
    for (Pass pass : passes) {
      outcomes.addAll(pass.outcomes());
      if (pass.failed()) {
        failed++;
      }
    }
    return new Report(found, outcomes, failed, deferred);
  }
}
