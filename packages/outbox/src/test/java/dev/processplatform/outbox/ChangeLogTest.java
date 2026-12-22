package dev.processplatform.outbox;

import static dev.processplatform.outbox.Samples.NOW;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.outbox.ChangeLog.Position;
import dev.processplatform.outbox.ChangeLog.Scope;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class ChangeLogTest {

  @Test
  void indexesEveryOutboxItemByWorkspaceAndInstantOfTheWrite() {
    Map<String, AttributeValue> item = OutboxItem.of("w-1", Samples.cancel(),
        NOW, NOW, Messages.withSchemas(), new ChangeLog.Entry("run",
            Scope.NONE.withRun("r-1").withCard("c-1").withBoard("b-1")));

    assertEquals("WS#w-1#CHANGES", item.get("gsi5pk").s());
    assertEquals("2026-12-10T12:00:00.000000000Z#e-2",
        item.get("gsi5sk").s());
    assertEquals("run", item.get("resourceType").s());
    assertEquals("r-1", item.get("scopeRunId").s());
    assertEquals("c-1", item.get("scopeCardId").s());
    assertEquals("b-1", item.get("scopeBoardId").s());
    assertFalse(item.containsKey("scopeTaskId"));
  }

  @Test
  void keepsOnlyTheIdsTheFactKnows() {
    Map<String, AttributeValue> item = OutboxItem.of("w-1", Samples.start(),
        NOW, NOW, Messages.withSchemas(),
        new ChangeLog.Entry("task", Scope.NONE.withTask("t-1")));

    assertEquals("t-1", item.get("scopeTaskId").s());
    assertFalse(item.containsKey("scopeBoardId"));
    assertFalse(item.containsKey("scopeCardId"));
    assertFalse(item.containsKey("scopeRunId"));
  }

  @Test
  void ordersTheKeysByTheInstantAndThenByTheEventId() {
    Instant instant = Instant.parse("2026-12-10T12:00:00Z");
    String start = new Position(instant, "").sortKey();
    String sameInstantLow = new Position(instant, "a-1").sortKey();
    String sameInstantHigh = new Position(instant, "f-9").sortKey();
    String later = new Position(instant.plusNanos(1), "0-0").sortKey();
    String earlier = new Position(instant.minusSeconds(1), "z-9").sortKey();
    List<String> keys = new ArrayList<>(
        List.of(later, sameInstantHigh, start, earlier, sameInstantLow));

    keys.sort(Comparator.naturalOrder());

    assertEquals(
        List.of(earlier, start, sameInstantLow, sameInstantHigh, later),
        keys);
  }

  @Test
  void readsThePositionBackFromTheKey() {
    Position position = new Position(Instant.parse("2026-12-10T12:00:00.5Z"),
        "e-1");

    assertEquals(Optional.of(position), Position.of(position.sortKey()));
    assertEquals(Optional.of(new Position(position.at(), "")),
        Position.of(new Position(position.at(), "").sortKey()));
  }

  @Test
  void refusesAKeyOutOfTheFormat() {
    assertEquals(Optional.empty(), Position.of("2026-12-10"));
    assertEquals(Optional.empty(),
        Position.of("2026-12-10T12:00:00.000000000Z-e-1"));
    assertEquals(Optional.empty(),
        Position.of("2026-13-10T12:00:00.000000000Z#e-1"));
  }
}
