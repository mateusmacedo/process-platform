package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.CLOCK;
import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.RetainedMessage;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** O vencimento das mensagens guardadas: só quem apaga emite. */
class ExpireRetainedMessagesTest {

  private static RetainedMessage until(String id, Instant expiry) {
    return new RetainedMessage(WORKSPACE, "pagamento", id, "evt-" + id,
        Optional.empty(), Map.of(), NOW.minusSeconds(3600), expiry);
  }

  private static List<RetainedMessage> expire(
      InMemoryRetainedMessages retained) {
    return await(new ExpireRetainedMessages(retained, CLOCK).execute()
        .collect().asList());
  }

  @Test
  void removesAndEmitsOnlyTheOnesThatExpired() {
    InMemoryRetainedMessages retained = new InMemoryRetainedMessages();
    RetainedMessage late = until("m-2", NOW);
    RetainedMessage later = until("m-3", NOW.minusSeconds(1));
    RetainedMessage valid = until("m-1", NOW.plusSeconds(1));
    List.of(valid, late, later).forEach(retained::put);

    assertEquals(List.of(later, late), expire(retained));
    assertEquals(List.of(valid), retained.all());
    assertEquals(List.of(), expire(retained));
  }

  @Test
  void theOneThatAnotherRemovedIsNotEmitted() {
    InMemoryRetainedMessages raced = new InMemoryRetainedMessages() {

      @Override
      public Uni<Boolean> remove(WorkspaceId workspace, String messageName,
          String messageId) {
        return Uni.createFrom().item(false);
      }
    };
    raced.put(until("m-1", NOW));

    assertEquals(List.of(), expire(raced));
  }

  @Test
  void theOnesRemovedBeforeAFailureAreEmitted() {
    InMemoryRetainedMessages failing = new InMemoryRetainedMessages() {

      @Override
      public Uni<Boolean> remove(WorkspaceId workspace, String messageName,
          String messageId) {
        return "m-2".equals(messageId)
            ? Uni.createFrom().failure(new IllegalStateException("fora"))
            : super.remove(workspace, messageName, messageId);
      }
    };
    failing.put(until("m-1", NOW.minusSeconds(2)));
    failing.put(until("m-2", NOW.minusSeconds(1)));
    List<String> seen = new ArrayList<>();
    var round = new ExpireRetainedMessages(failing, CLOCK).execute()
        .invoke(message -> seen.add(message.messageId())).collect().asList()
        .await();

    assertThrows(IllegalStateException.class, round::indefinitely);
    assertEquals(List.of("m-1"), seen);
  }
}
