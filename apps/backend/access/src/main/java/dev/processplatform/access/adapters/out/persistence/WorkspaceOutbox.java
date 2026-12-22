package dev.processplatform.access.adapters.out.persistence;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.access.core.domain.model.WorkspaceDeleted;
import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.outbox.Messages;
import dev.processplatform.outbox.OutboxEvent;
import dev.processplatform.outbox.OutboxItem;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * NOTE: o item de outbox do fato de exclusão do workspace, no envelope do ADR
 * 0032 e na forma da lib {@code outbox}, a mesma do {@code board}, do
 * {@code run} e do {@code task} (ADR 0046). O tipo tem esquema em
 * {@code packages/contracts}, e por isso o item entra no índice de pendentes
 * ({@code gsi3}) que o publicador do {@code access-consumer} lê. A pessoa que
 * excluiu é o {@code actor}, e o pedido que excluiu é a correlação e a causa.
 */
@ApplicationScoped
public class WorkspaceOutbox {

  static final String DELETED = "workspace.deleted.v1";
  static final String ORIGIN = "access";
  static final String RESOURCE = "workspace";
  static final Duration LIFETIME = Duration.ofDays(7);
  private static final Messages MESSAGES = Messages.withSchemas();

  private final Clock clock;
  private final Supplier<String> eventIds;

  @Inject
  public WorkspaceOutbox(Clock clock) {
    this(clock, () -> UUID.randomUUID().toString());
  }

  WorkspaceOutbox(Clock clock, Supplier<String> eventIds) {
    this.clock = clock;
    this.eventIds = eventIds;
  }

  /** O item do fato, com a versão que o workspace terá depois da exclusão. */
  Map<String, AttributeValue> deletionItem(WorkspaceDeleted fact,
      long newVersion) {
    Instant recordedAt = clock.instant();
    String workspaceId = fact.workspace().value();
    String person = fact.deletedBy().value();
    OutboxEvent event = new OutboxEvent(eventIds.get(), DELETED, workspaceId,
        workspaceId, newVersion, person, fact.correlationId(),
        fact.correlationId(), ORIGIN, fact.occurredAt().toString(),
        body(workspaceId, person));
    return OutboxItem.of(workspaceId, event, recordedAt,
        recordedAt.plus(LIFETIME), MESSAGES,
        new ChangeLog.Entry(RESOURCE, ChangeLog.Scope.NONE));
  }

  private static String body(String workspaceId, String person) {
    ObjectNode body = JsonNodeFactory.instance.objectNode();
    body.put("workspaceId", workspaceId);
    body.put("deletedBy", person);
    return body.toString();
  }
}
