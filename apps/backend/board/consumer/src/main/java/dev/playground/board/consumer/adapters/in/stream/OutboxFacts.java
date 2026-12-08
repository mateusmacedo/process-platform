package dev.playground.board.consumer.adapters.in.stream;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.playground.board.core.BoardError;
import dev.playground.board.core.application.service.FollowDoneChildren;
import dev.playground.board.core.application.service.Reaction;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.IdempotencyKey;
import dev.playground.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.Objects;
import java.util.Optional;
import org.jboss.logging.Logger;

/**
 * Traduz o fato da outbox do {@code board} (ADR 0032) que chega pelo stream no
 * comando da política "o pai acompanha os filhos" (ADR 0037): o movimento de
 * um cartão que mudou de coluna e o arquivamento do cartão escolhido. O
 * descendente arquivado junto com ele fica de fora, porque o pai dele foi
 * arquivado na mesma transação.
 *
 * <p>
 * NOTE: o resto do stream (agregados, recibos, histórico e os outros fatos)
 * passa sem efeito. O fato malformado é registrado e descartado, porque
 * entregá-lo de novo não o conserta; a falha do comando sobe, para a Lambda
 * entregar o registro de novo.
 */
@ApplicationScoped
public class OutboxFacts implements Changes {

  static final String MOVED = "card.moved.v1";
  static final String ARCHIVED = "card.archived.v1";
  private static final String OUTBOX_SORT_KEY = "EVENT";
  private static final String OUTBOX_PARTITION = "#OUTBOX#";
  private static final Logger LOG = Logger.getLogger(OutboxFacts.class);

  /** O envelope do fato, com o corpo já lido. */
  private record Fact(String eventId, String type, String workspaceId,
      String aggregateId, String correlationId, JsonNode body) {
  }

  private final FollowDoneChildren followDoneChildren;
  private final ObjectMapper json;

  @Inject
  public OutboxFacts(FollowDoneChildren followDoneChildren,
      ObjectMapper json) {
    this.followDoneChildren = Objects.requireNonNull(followDoneChildren,
        "followDoneChildren");
    this.json = Objects.requireNonNull(json, "json");
  }

  @Override
  public Uni<Void> apply(ChangeRecord change) {
    if (!isOutboxInsert(change)) {
      return Uni.createFrom().voidItem();
    }
    Optional<Fact> fact = factOf(change);
    if (fact.isEmpty() || !followsChildren(fact.get())) {
      return Uni.createFrom().voidItem();
    }
    Optional<FollowDoneChildren.Command> command = commandOf(fact.get(),
        change);
    if (command.isEmpty()) {
      return Uni.createFrom().voidItem();
    }
    return followDoneChildren.execute(command.get())
        .invoke(reaction -> logged(fact.get(), reaction)).replaceWithVoid();
  }

  private static boolean isOutboxInsert(ChangeRecord change) {
    boolean outboxKey = change.text("sk").filter(OUTBOX_SORT_KEY::equals)
        .isPresent()
        && change.text("pk").filter(pk -> pk.contains(OUTBOX_PARTITION))
            .isPresent();
    return change.isInsert() && outboxKey;
  }

  private Optional<Fact> factOf(ChangeRecord change) {
    Optional<String> type = change.text("type");
    if (type.isEmpty() || !(MOVED.equals(type.get())
        || ARCHIVED.equals(type.get()))) {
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
    return Optional.of(new Fact(eventId.get(), type.get(), workspaceId.get(),
        aggregateId.get(), correlationId.get(), body.get()));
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

  private static boolean followsChildren(Fact fact) {
    if (MOVED.equals(fact.type())) {
      String from = fact.body().path("fromColumnId").asText();
      String to = fact.body().path("toColumnId").asText();
      return !from.equals(to);
    }
    JsonNode with = fact.body().path("with");
    return with.isMissingNode() || with.isNull();
  }

  private static Optional<FollowDoneChildren.Command> commandOf(Fact fact,
      ChangeRecord change) {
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

  private static void logged(Fact fact, Reaction reaction) {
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
