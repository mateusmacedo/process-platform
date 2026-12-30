package dev.processplatform.board.consumer.adapters.in.stream;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.jboss.logging.Logger;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.consumer.adapters.in.WorkspaceRefusals;
import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.application.service.AdmitCapacityWaits;
import dev.processplatform.board.core.application.service.AdmitWaitingOccurrences;
import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.board.core.application.service.RunAutomations;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.StreamChanges;
import dev.processplatform.outbox.StreamRecord;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Traduz o fato da outbox do {@code board} (ADR 0032) que chega pelo stream
 * nos comandos que reagem a ele. O movimento de um cartão que mudou de coluna
 * e o arquivamento do cartão escolhido vão para a política "o pai acompanha
 * os filhos" (ADR 0037); o descendente arquivado junto fica de fora dela,
 * porque o pai dele foi arquivado na mesma transação. Os fatos que abrem vaga
 * numa coluna (a saída do cartão, o arquivamento, inclusive de descendente, o
 * limite que muda ou sai e a espera que volta à fila) vão para a admissão das
 * esperas por vaga (ADR 0042), depois da política: primeiro a dos cartões que
 * esperam por um marco, e então a das ocorrências que esperam para criar um.
 *
 * <p>
 * NOTE: o resto do stream (agregados, recibos, histórico e os outros fatos)
 * passa sem efeito. O fato malformado é registrado e descartado, porque
 * entregá-lo de novo não o conserta; a falha da política sobe, para a Lambda
 * entregar o registro de novo. A admissão disputada ({@code conflict} ou
 * {@code precondition_failed}) não trava o lote: fica no log, e o
 * reconciliador tenta de novo a cada minuto.
 */
@ApplicationScoped
public class OutboxFacts implements StreamChanges {

  static final String MOVED = "card.moved.v1";
  static final String ARCHIVED = "card.archived.v1";
  static final String LIMIT_SET = "column.wip-limit-set.v1";
  static final String LIMIT_REMOVED = "column.wip-limit-removed.v1";
  static final String WAIT_RETRIED = "card.capacity-wait-retried.v1";
  static final String CREATED = "card.created.v1";
  /** NOTE: a lista fechada também dá o nome do span do fato (ADR 0055). */
  static final Set<String> READ = Set.of(MOVED, ARCHIVED, LIMIT_SET,
      LIMIT_REMOVED, WAIT_RETRIED, CREATED);
  private static final Set<String> AUTOMATED = Set.of(CREATED, MOVED, ARCHIVED);
  /** Os tipos de cartão que as automações ouvem são todos da versão 1. */
  private static final int VERSION = 1;
  private static final Set<BoardError.Code> DISPUTES = Set.of(
      BoardError.Code.CONFLICT, BoardError.Code.PRECONDITION_FAILED);
  private static final String OUTBOX_SORT_KEY = "EVENT";
  private static final String OUTBOX_PARTITION = "#OUTBOX#";
  private static final Logger LOG = Logger.getLogger(OutboxFacts.class);

  private final AdmitCapacityWaits admitCapacityWaits;
  private final AdmitWaitingOccurrences admitWaitingOccurrences;
  private final RunAutomations runAutomations;
  private final ObjectMapper json;

  @Inject
  public OutboxFacts(AdmitCapacityWaits admitCapacityWaits,
      AdmitWaitingOccurrences admitWaitingOccurrences,
      RunAutomations runAutomations, ObjectMapper json) {
    this.admitWaitingOccurrences = Objects.requireNonNull(
        admitWaitingOccurrences, "admitWaitingOccurrences");
    this.runAutomations = Objects.requireNonNull(runAutomations,
        "runAutomations");
    this.admitCapacityWaits = Objects.requireNonNull(admitCapacityWaits,
        "admitCapacityWaits");
    this.json = Objects.requireNonNull(json, "json");
  }

  @Override
  public Uni<Void> apply(StreamRecord change) {
    if (!isOutboxInsert(change)) {
      return Uni.createFrom().voidItem();
    }
    Optional<OutboxFact> read = factOf(change);
    if (read.isEmpty()) {
      return Uni.createFrom().voidItem();
    }
    OutboxFact fact = read.get();
    return admitted(fact, change).chain(() -> automated(fact));
  }

  @Override
  public Optional<String> tracedType(StreamRecord change) {
    if (!isOutboxInsert(change)) {
      return Optional.empty();
    }
    return change.text("type").filter(READ::contains);
  }

  private static boolean isOutboxInsert(StreamRecord change) {
    boolean outboxKey = change.text("sk").filter(OUTBOX_SORT_KEY::equals)
        .isPresent()
        && change.text("pk").filter(pk -> pk.contains(OUTBOX_PARTITION))
            .isPresent();
    return change.isInsert() && outboxKey;
  }

  private Optional<OutboxFact> factOf(StreamRecord change) {
    Optional<String> type = change.text("type");
    if (type.isEmpty() || !READ.contains(type.get())) {
      return Optional.empty();
    }
    Optional<String> eventId = filled(change, "eventId")
        .filter(OutboxFacts::isIdempotencyKey);
    Optional<String> workspaceId = filled(change, "workspaceId");
    Optional<String> aggregateId = filled(change, "aggregateId");
    Optional<String> correlationId = filled(change, "correlationId");
    Optional<JsonNode> body = filled(change, "body").flatMap(this::parsed);
    boolean complete = eventId.isPresent() && workspaceId.isPresent()
        && aggregateId.isPresent() && correlationId.isPresent()
        && body.isPresent();
    if (!complete) {
      LOG.warnf("Malformed outbox fact discarded sequenceNumber=%s type=%s",
          change.sequenceNumber(), type.get());
      return Optional.empty();
    }
    return Optional.of(new OutboxFact(eventId.get(), type.get(),
        workspaceId.get(), aggregateId.get(), correlationId.get(),
        body.get(), change.integer("chainDepth"),
        change.text("automationId").orElse(null)));
  }

  /**
   * WHY: o id do evento vira chave de efeito e de idempotência; um id que o
   * núcleo recusa descarta o fato na leitura, como o caminho da política fazia.
   */
  private static boolean isIdempotencyKey(String value) {
    try {
      new IdempotencyKey(value);
      return true;
    } catch (BoardError | IllegalArgumentException invalid) {
      return false;
    }
  }

  private static Optional<String> filled(StreamRecord change,
      String attribute) {
    return change.text(attribute).filter(value -> !value.isBlank());
  }

  private Optional<JsonNode> parsed(String body) {
    try {
      return Optional.of(json.readTree(body));
    } catch (JsonProcessingException malformed) {
      return Optional.empty();
    }
  }

  private Uni<Void> admitted(OutboxFact fact, StreamRecord change) {
    Optional<AdmitCapacityWaits.Command> command = CapacityOpenings
        .commandOf(fact);
    if (command.isEmpty()) {
      return Uni.createFrom().voidItem();
    }
    String column = command.get().column().value();
    return admitCapacityWaits.execute(command.get())
        .invoke(handling -> loggedWithKeysOf(fact,
            () -> admissionLogged(fact, column, handling)))
        .chain(() -> admitWaitingOccurrences.execute(command.get()))
        .invoke(OccurrenceLines::handled).replaceWithVoid()
        .onFailure(OutboxFacts::isDispute).recoverWithItem(dispute -> {
          loggedWithKeysOf(fact, () -> LOG.warnf(
              "Capacity admission disputed; the reconciler retries"
                  + " sequenceNumber=%s eventId=%s columnId=%s code=%s",
              change.sequenceNumber(), fact.eventId(), column,
              ((BoardError) dispute).code().value()));
          return null;
        });
  }

  /**
   * Roda as automações do quadro para o cartão do fato. Só a falha de
   * infraestrutura sobe; a falha de regra vira resultado da execução.
   */
  private Uni<Void> automated(OutboxFact fact) {
    if (!AUTOMATED.contains(fact.type()) || !firesAutomations(fact)) {
      return Uni.createFrom().voidItem();
    }
    RunAutomations.Trigger trigger = new RunAutomations.Trigger(
        fact.eventId(), eventNameOf(fact.type()), VERSION,
        fact.correlationId(), fact.chainDepth(),
        Optional.ofNullable(fact.automationId()),
        Optional.of(new CardId(fact.aggregateId())));
    RunAutomations.Refusal refusal = new RunAutomations.Refusal();
    return runAutomations.execute(new RunAutomations.Command(
        new WorkspaceId(fact.workspaceId()), Optional.empty(), trigger),
        refusal)
        .invoke(runs -> loggedWithKeysOf(fact,
            () -> automationsLogged(fact, refusal, runs.size())))
        .replaceWithVoid();
  }

  private static void automationsLogged(OutboxFact fact,
      RunAutomations.Refusal refusal, int executions) {
    if (refusal.refused()) {
      WorkspaceRefusals.refused(WorkspaceRefusals.AUTOMATION,
          fact.workspaceId());
    }
    LOG.infof("Automations ran eventId=%s type=%s executions=%d",
        fact.eventId(), fact.type(), executions);
  }

  /**
   * WHY: o gatilho {@code card.moved} é a troca de coluna; reordenar dentro da
   * mesma coluna não dispara automação. O {@code card.archived} é só do cartão
   * escolhido: os descendentes que saem junto não disparam, como a política
   * antiga fazia.
   */
  static boolean firesAutomations(OutboxFact fact) {
    if (MOVED.equals(fact.type())) {
      return fact.changesColumn();
    }
    if (ARCHIVED.equals(fact.type())) {
      return fact.isChosenRoot();
    }
    return true;
  }

  /**
   * O nome do evento sem a versão: {@code card.moved.v1} é {@code card.moved}.
   */
  static String eventNameOf(String type) {
    return type.substring(0, type.lastIndexOf(".v"));
  }

  private static boolean isDispute(Throwable failure) {
    return failure instanceof BoardError error
        && DISPUTES.contains(error.code());
  }

  private static void loggedWithKeysOf(OutboxFact fact, Runnable line) {
    LogContext.during(LogContext.ofMessage(fact.workspaceId(),
        fact.correlationId(), fact.body()), line);
  }

  private static void admissionLogged(OutboxFact fact, String column,
      Handling handling) {
    if (Handling.WORKSPACE_DELETED.equals(handling.detail())) {
      WorkspaceRefusals.refused(WorkspaceRefusals.CAPACITY,
          fact.workspaceId());
    }
    if (handling.kind() == Handling.Kind.APPLIED) {
      LOG.infof("Capacity waits admitted after a slot opened eventId=%s"
          + " type=%s columnId=%s detail=%s", fact.eventId(), fact.type(),
          column, handling.detail());
    }
  }

}
