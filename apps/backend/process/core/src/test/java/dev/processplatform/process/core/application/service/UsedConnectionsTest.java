package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.WS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.WorkspaceConnections;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

class UsedConnectionsTest {

  /**
   * As leituras ficam pendentes até o teste as soltar, uma a uma, para contar
   * quantas estão abertas ao mesmo tempo.
   */
  private static final class HeldConnections extends InMemoryConnections {

    private final Deque<Runnable> held = new ArrayDeque<>();
    private int open;
    private int mostOpen;
    private int reads;

    @Override
    public Uni<Connection> find(WorkspaceId workspace, ConnectionId id) {
      return Uni.createFrom().emitter(emitter -> {
        reads++;
        open++;
        mostOpen = Math.max(mostOpen, open);
        held.add(() -> {
          open--;
          emitter.complete(null);
        });
      });
    }

    void releaseAll() {
      while (!held.isEmpty()) {
        held.poll().run();
      }
    }
  }

  @Test
  void readsAtMostTheConcurrencyLimitAtATime() {
    HeldConnections connections = new HeldConnections();
    Set<ConnectionId> used = new LinkedHashSet<>();
    for (int index = 0; index < 50; index++) {
      used.add(new ConnectionId("c-" + index));
    }
    AtomicReference<WorkspaceConnections> found = new AtomicReference<>();

    UsedConnections.of(connections, WS, used).subscribe().with(found::set);
    connections.releaseAll();

    assertEquals(UsedConnections.CONCURRENCY, connections.mostOpen);
    assertEquals(50, connections.reads);
    assertNotNull(found.get());
  }
}
