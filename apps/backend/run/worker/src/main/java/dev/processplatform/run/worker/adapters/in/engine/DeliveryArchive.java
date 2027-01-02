package dev.processplatform.run.worker.adapters.in.engine;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;

import dev.processplatform.run.core.domain.model.AppliedDelivery;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import io.temporal.workflow.Workflow;

/**
 * As entregas aplicadas que já não cabem no recomeço do histórico (ADR 0029):
 * o workflow arquiva as mais antigas de cada tipo antes de tirá-las da memória
 * e, depois disso, procura no arquivo a que não reconhece.
 *
 * <p>
 * INVARIANT: o id está sempre na memória ou no arquivo; só sai da memória o que
 * a atividade já gravou. A execução que nunca arquivou não chama atividade
 * nenhuma aqui.
 *
 * <p>
 * NOTE: roda nas threads do {@link InterpreterWorkflow}; as atividades tentam
 * sem limite, e a entrega espera o arquivo responder.
 */
final class DeliveryArchive {

  static final String ARCHIVE_VERSION = "applied-delivery-archive";
  private static final int WITH_ARCHIVE = 1;

  /** Quantas entregas vão em cada atividade, para ela caber no prazo. */
  static final int BATCH = 500;

  private final Logger log;
  private final WorkflowMeasures measures;
  private final Map<AppliedDelivery.Kind, Set<String>> ids = new EnumMap<>(
      AppliedDelivery.Kind.class);
  private final Map<String, MessageVerdict.Accepted> messages;
  private final Set<String> consulting = new HashSet<>();
  private RunActivityCalls calls;
  private String operation;
  private boolean older;

  DeliveryArchive(Logger log, WorkflowMeasures measures,
      Set<String> milestoneAnswers, Set<String> capacityExpiries,
      Set<String> broadcasts, Set<String> requests,
      Map<String, MessageVerdict.Accepted> messages) {
    this.log = log;
    this.measures = measures;
    this.messages = messages;
    ids.put(AppliedDelivery.Kind.MILESTONE_ANSWER, milestoneAnswers);
    ids.put(AppliedDelivery.Kind.CAPACITY_EXPIRY, capacityExpiries);
    ids.put(AppliedDelivery.Kind.SIGNAL_BROADCAST, broadcasts);
    ids.put(AppliedDelivery.Kind.REQUEST, requests);
    ids.put(AppliedDelivery.Kind.MESSAGE, messages.keySet());
  }

  void identify(String correlationId, RunActivityCalls activityCalls) {
    operation = correlationId;
    calls = activityCalls;
  }

  /** Repõe se o histórico anterior já arquivou alguma entrega. */
  void restore(boolean archivedBefore) {
    older = archivedBefore;
  }

  /** Se há entregas que só o arquivo conhece. */
  boolean hasOlder() {
    return older;
  }

  /**
   * Se algum tipo passou do que o recomeço leva e a execução arquiva. WHY: o
   * marcador só é consultado nesse caso, para os demais históricos não o
   * ganharem.
   */
  boolean isDue() {
    return ids.values().stream()
        .anyMatch(kept -> kept.size() > ContinuationDraft.KEPT)
        && Workflow.getVersion(ARCHIVE_VERSION, Workflow.DEFAULT_VERSION,
            WITH_ARCHIVE) >= WITH_ARCHIVE;
  }

  /**
   * Arquiva as entregas mais antigas de cada tipo e as tira da memória. NOTE: o
   * que chega enquanto a atividade roda fica na memória.
   */
  void archiveOldest() {
    List<AppliedDelivery> oldest = new ArrayList<>();
    ids.forEach((kind, kept) -> kept.stream()
        .limit(Math.max(0, kept.size() - ContinuationDraft.KEPT))
        .forEach(id -> oldest.add(deliveryOf(kind, id))));
    for (int from = 0; from < oldest.size(); from += BATCH) {
      calls.archive(List.copyOf(
          oldest.subList(from, Math.min(from + BATCH, oldest.size()))));
    }
    older = true;
    oldest.forEach(sent -> ids.get(sent.kind()).remove(sent.id()));
    report(oldest);
  }

  private AppliedDelivery deliveryOf(AppliedDelivery.Kind kind, String id) {
    return new AppliedDelivery(kind, id,
        kind == AppliedDelivery.Kind.MESSAGE ? messages.get(id) : null);
  }

  private void report(List<AppliedDelivery> archived) {
    String run = Workflow.getInfo().getWorkflowId();
    for (AppliedDelivery.Kind kind : ids.keySet()) {
      int quantity = (int) archived.stream()
          .filter(sent -> sent.kind() == kind).count();
      if (quantity == 0) {
        continue;
      }
      String type = WorkflowMeasures.nameOf(kind);
      log.info("Entregas aplicadas arquivadas run={} tipo={} quantidade={}"
          + " operação={}", run, type, quantity, operation);
      measures.deliveriesArchived(kind, quantity);
    }
  }

  /**
   * A entrega arquivada, ou {@code null} quando ela é nova ou a execução nunca
   * arquivou.
   *
   * <p>
   * WHY: o escopo é destacado porque o cancelamento da execução, que
   * interromperia a consulta, derrubaria o pedido sem resposta.
   */
  private AppliedDelivery find(AppliedDelivery.Kind kind, String id) {
    if (!older) {
      return null;
    }
    String consulted = kind + " " + id;
    consulting.add(consulted);
    AppliedDelivery[] found = new AppliedDelivery[1];
    try {
      Workflow.newDetachedCancellationScope(
          () -> found[0] = calls.archived(kind, id)).run();
    } finally {
      consulting.remove(consulted);
    }
    if (found[0] != null) {
      String run = Workflow.getInfo().getWorkflowId();
      String type = WorkflowMeasures.nameOf(kind);
      log.info("Entrega reconhecida pelo arquivo das aplicadas run={} tipo={}"
          + " operação={}", run, type, operation);
      measures.repeatedInArchive(kind);
    }
    return found[0];
  }

  boolean hasRequest(String id) {
    return find(AppliedDelivery.Kind.REQUEST, id) != null;
  }

  boolean hasCapacityExpiry(String id) {
    return find(AppliedDelivery.Kind.CAPACITY_EXPIRY, id) != null;
  }

  boolean hasMilestoneAnswer(String id) {
    return find(AppliedDelivery.Kind.MILESTONE_ANSWER, id) != null;
  }

  boolean hasSignalBroadcast(String id) {
    return find(AppliedDelivery.Kind.SIGNAL_BROADCAST, id) != null;
  }

  /** A resposta que a mensagem teve, ou {@code null} quando ela é nova. */
  MessageVerdict.Accepted messageVerdict(String id) {
    AppliedDelivery kept = find(AppliedDelivery.Kind.MESSAGE, id);
    return kept == null ? null : kept.verdict();
  }

  /** Espera a consulta em curso da mesma mensagem, para ter a resposta dela. */
  void awaitMessage(String id) {
    String consulted = AppliedDelivery.Kind.MESSAGE + " " + id;
    if (consulting.contains(consulted)) {
      Workflow.await(() -> !consulting.contains(consulted));
    }
  }

  /** Espera as consultas em curso, antes de responder o que ficou na fila. */
  void awaitConsultations() {
    if (!consulting.isEmpty()) {
      Workflow.await(consulting::isEmpty);
    }
  }
}
