package dev.processplatform.access.adapters.out.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceDeleted;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class WorkspaceOutboxTest {

  private static final Instant NOW = Instant.parse("2026-12-17T01:42:08Z");
  private static final WorkspaceDeleted FACT = new WorkspaceDeleted(
      new WorkspaceId("w-1"), new PersonId("p-ana"), NOW, "req-1");

  private final WorkspaceOutbox outbox = new WorkspaceOutbox(
      Clock.fixed(NOW, ZoneOffset.UTC));

  @Test
  void givesEachDeletionANewEventId() {
    Map<String, AttributeValue> first = outbox.deletionItem(FACT, 2);
    Map<String, AttributeValue> second = outbox.deletionItem(FACT, 2);

    String eventId = first.get("eventId").s();
    assertEquals(eventId, UUID.fromString(eventId).toString());
    assertNotEquals(eventId, second.get("eventId").s());
    assertEquals("WS#w-1#OUTBOX#" + eventId, first.get("pk").s());
  }

  @Test
  void ordersThePendingEventByTheMomentItWasRecorded() {
    Map<String, AttributeValue> event = outbox.deletionItem(FACT, 2);

    assertEquals("WS#w-1#OUTBOX", event.get("gsi3pk").s());
    assertTrue(event.get("gsi3sk").s()
        .endsWith("#" + event.get("eventId").s()));
    assertEquals("workspace", event.get("resourceType").s());
  }
}
