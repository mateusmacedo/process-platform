package dev.processplatform.run.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class MigrationCommandOutboxTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final Instant NOW = Instant.parse("2026-12-19T12:00:00Z");
  private static final CommandContext CONTEXT = new CommandContext(
      Actor.system(), new IdempotencyKey("k-1"), "hash-1", "corr-1");

  private static Map<String, AttributeValue> command() {
    return OutboxItem.command(WORKSPACE, "run.migrate-requested.v1", "r-1",
        "{\"planId\":\"plan-1\",\"runId\":\"r-1\"}", CONTEXT, NOW,
        new ChangeLog.Entry(OutboxItem.RESOURCE_TYPE, ChangeLog.Scope.NONE));
  }

  @Test
  void carriesTheCommandTypeTheAggregateAndTheBodyOfTheRequest() {
    Map<String, AttributeValue> item = command();

    assertEquals("run.migrate-requested.v1", item.get("type").s());
    assertEquals("r-1", item.get("aggregateId").s());
    assertEquals("{\"planId\":\"plan-1\",\"runId\":\"r-1\"}",
        item.get("body").s());
    assertEquals("run", item.get("origin").s());
    assertEquals("corr-1", item.get("correlationId").s());
  }

  @Test
  void theCommandCarriesTheRequestKeyAsCausationSoThePublisherReadsIt() {
    Map<String, AttributeValue> item = command();

    assertEquals("k-1", item.get("causationId").s());
    assertTrue(dev.processplatform.outbox.OutboxItem.eventOf(item).isPresent());
  }

  @Test
  void theSameCommandGetsTheSameEventIdWhenWrittenAgain() {
    assertEquals(command().get("eventId").s(), command().get("eventId").s());
  }
}
