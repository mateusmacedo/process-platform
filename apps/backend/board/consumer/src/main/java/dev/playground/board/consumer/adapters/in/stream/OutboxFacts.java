package dev.playground.board.consumer.adapters.in.stream;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.playground.board.core.BoardError;
import dev.playground.board.core.application.service.AdmitCapacityWaits;
import dev.playground.board.core.application.service.FollowDoneChildren;
import dev.playground.board.core.application.service.Handling;
import dev.playground.board.core.application.service.Reaction;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.IdempotencyKey;
import dev.playground.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jboss.logging.Logger;

/**
 * Traduz o fato da outbox do {@code board} (ADR 0032) que chega pelo stream
 * nos comandos que reagem a ele. O movimento de um cartão que mudou de coluna
 * e o arquivamento do cartão escolhido vão para a política "o pai acompanha
 * os filhos" (ADR 0037); o descendente arquivado junto fica de fora dela,
 * porque o pai dele foi arquivado na mesma transação. Os fatos que abrem vaga
 * numa coluna (a saída do cartão, o arquivamento, inclusive de descendente, o
 * limite que muda ou sai e a espera que volta à fila) vão para a admissão das
 * esperas por vaga (ADR 0042), depois da política.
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
public class OutboxFacts implements Changes {

  static final String MOVED = "card.moved.v1";
  static final String ARCHIVED = "card.archived.v1";
  static final String LIMIT_SET = "column.wip-limit-set.v1";
  static final String LIMIT_REMOVED = "column.wip-limit-removed.v1";
  static final String WAIT_RETRIED = "card.capacity-wait-retried.v1";
  private static final Set<String> READ = Set.of(MOVED, ARCHIVED, LIMIT_SET,
      LIMIT_REMOVED, WAIT_RETRIED);
  private static final Set<BoardError.Code> DISPUTES = Set.of(
      BoardError.Code.CONFLICT, BoardError.Code.PRECONDITION_FAILED);
  private static final String OUTBOX_SORT_KEY = "EVENT";
  private static final String OUTBOX_PARTITION = "#OUTBOX#";
  private static final Logger LOG = Logger.getLogger(OutboxFacts.class);

  private final FollowDoneChildren followDoneChildren;
  private final AdmitCapacityWaits admitCapacityWaits;
  private final ObjectMapper json;

  @Inject
  public OutboxFacts(FollowDoneChildren followDoneChildren,
      AdmitCapacityWaits admitCapacityWaits, ObjectMapper json) {
    this.followDoneChildren = Objects.requireNonNull(followDoneChildren,
        "followDoneChildren");
    this.admitCapacityWaits = Objects.requireNonNull(admitCapacityWaits,
        "admitCapacityWaits");
    this.json = Objects.requireNonNull(json, "json");
  }

  @Override
  public Uni<Void> apply(ChangeRecord change) {
    if (!isOutboxInsert(change)) {
      return Uni.createFrom().voidItem();
    }
    Optional<OutboxFact> read = factOf(change);
    if (read.isEmpty()) {
      return Uni.createFrom().voidItem();
    }
    OutboxFact fact = read.get();
    return followed(fact, change).chain(() -> admitted(fact, change));
  }

  private static boolean isOutboxInsert(ChangeRecord change) {
    boolean outboxKey = change.text("sk").filter(OUTBOX_SORT_KEY::equals)
        .isPresent()
        && change.text("pk").filter(pk -> pk.contains(OUTBOX_PARTITION))
            .isPresent();
    return change.isInsert() && outboxKey;
  }

  private Optional<OutboxFact> factOf(ChangeRecord change) {
    Optional<String> type = change.text("type");
    if (type.isEmpty() || !READ.contains(type.get())) {
      return Optional.empty();
    }
    Optional<String> eventId = filled(change, "eventId");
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
        body.get()));
  }

  private static Optional<String> filled(ChangeRecord change,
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

  private Uni<Void> followed(OutboxFact fact, ChangeRecord change) {
    if (!followsChildren(fact)) {
      return Uni.createFrom().voidItem();
    }
    Optional<FollowDoneChildren.Command> command = followCommandOf(fact,
        change);
    if (command.isEmpty()) {
      return Uni.createFrom().voidItem();
    }
    return followDoneChildren.execute(command.get())
        .invoke(reaction -> logged(fact, reaction)).replaceWithVoid();
  }

  private static boolean followsChildren(OutboxFact fact) {
    if (MOVED.equals(fact.type())) {
      return fact.changesColumn();
    }
    return ARCHIVED.equals(fact.type()) && fact.isChosenRoot();
  }

  private static Optional<FollowDoneChildren.Command> followCommandOf(
      OutboxFact fact, ChangeRecord change) {
    try {
      return Optional.of(new FollowDoneChildren.Command(
          new WorkspaceId(fact.workspaceId()),
          new CardId(fact.aggregateId()), new IdempotencyKey(fact.eventId()),
          fact.correlationId()));
    } catch (BoardError | IllegalArgumentException invalid) {
      LOG.warnf("Malformed outbox fact discarded sequenceNumber=%s"
          + " eventId=%s reason=%s", change.sequenceNumber(), fact.eventId(),
          invalid.getMessage());
      return Optional.empty();
    }
  }

  private Uni<Void> admitted(OutboxFact fact, ChangeRecord change) {
    Optional<AdmitCapacityWaits.Command> command = CapacityOpenings
        .commandOf(fact);
    if (command.isEmpty()) {
      return Uni.createFrom().voidItem();
    }
    String column = command.get().column().value();
    return admitCapacityWaits.execute(command.get())
        .invoke(handling -> admissionLogged(fact, column, handling))
        .onFailure(OutboxFacts::isDispute).recoverWithItem(dispute -> {
          LOG.warnf("Capacity admission disputed; the reconciler retries"
              + " sequenceNumber=%s eventId=%s columnId=%s code=%s",
              change.sequenceNumber(), fact.eventId(), column,
              ((BoardError) dispute).code().value());
          return null;
        }).replaceWithVoid();
  }

  private static boolean isDispute(Throwable failure) {
    return failure instanceof BoardError error
        && DISPUTES.contains(error.code());
  }

  private static void admissionLogged(OutboxFact fact, String column,
      Handling handling) {
    if (handling.kind() == Handling.Kind.APPLIED) {
      LOG.infof("Capacity waits admitted after a slot opened eventId=%s"
          + " type=%s columnId=%s detail=%s", fact.eventId(), fact.type(),
          column, handling.detail());
    }
  }

  private static void logged(OutboxFact fact, Reaction reaction) {
    if (reaction.kind() == Reaction.Kind.MOVED) {
      LOG.infof("Parent card followed its children to the done column"
          + " eventId=%s childId=%s parentId=%s", fact.eventId(),
          fact.aggregateId(), reaction.moved().get().card().id().value());
    }
    if (reaction.kind() == Reaction.Kind.REFUSED) {
      LOG.infof("Parent card stayed: the board refused the move eventId=%s"
          + " childId=%s code=%s", fact.eventId(), fact.aggregateId(),
          reaction.refusal().get().code().value());
    }
  }
}
