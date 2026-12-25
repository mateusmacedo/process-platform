package dev.processplatform.run.worker.adapters.in.queue;

import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.START;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.smallrye.mutiny.Uni;

class InboxRoutesTest {

  private static InboxRoute routeOf(String type) {
    return new InboxRoute() {
      @Override
      public String type() {
        return type;
      }

      @Override
      public Uni<String> deliver(InboxMessage message) {
        return Uni.createFrom().item(OWN_LINE);
      }
    };
  }

  @Test
  void findsTheRouteOfEachType() {
    InboxRoute start = routeOf(START);
    InboxRoutes routes = new InboxRoutes(
        List.of(start, routeOf("task.decided.v1")));

    assertSame(start, routes.find(START).orElseThrow());
    assertEquals(2, routes.size());
    assertTrue(routes.find("card.milestone-applied.v1").isEmpty());
  }

  @Test
  void refusesTwoRoutesForTheSameType() {
    List<InboxRoute> routes = List.of(routeOf(START), routeOf(START));

    IllegalStateException refused = assertThrows(IllegalStateException.class,
        () -> new InboxRoutes(routes));

    assertEquals("Duas rotas para o tipo " + START, refused.getMessage());
  }
}
