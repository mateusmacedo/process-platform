package dev.processplatform.integration.consumer.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.consumer.adapters.out.http.DestinationGuard;
import dev.processplatform.integration.core.application.service.InMemoryInboundIntegrations;
import dev.processplatform.integration.core.application.service.InMemoryMachineClients;
import dev.processplatform.integration.core.application.service.InMemoryWorkspaceClosures;
import dev.processplatform.integration.core.application.service.StubWorkspaceStatus;
import dev.processplatform.integration.core.application.service.Scenario;
import io.smallrye.mutiny.Uni;
import io.vertx.core.Vertx;

class UseCasesTest {

  @Test
  void buildsTheCollaboratorsFromTheConfiguredNames() {
    UseCases useCases = new UseCases();
    Scenario scenario = new Scenario();
    Vertx vertx = Vertx.vertx();
    try {
      assertEquals("integration-test",
          useCases.tableName("integration-test").value());
      assertEquals("process-platform/test/integration/webhooks/",
          useCases.webhookSecretPrefix(
              "process-platform/test/integration/webhooks/").value());
      DestinationGuard guard = useCases.destinationGuard(vertx,
          Optional.of("local"), Optional.of(" 127.0.0.1:8080, ,"));
      assertNotNull(useCases.webhookSender(vertx, guard));
      assertNotNull(useCases.clock());
      assertNotNull(useCases.fanOutEvent(scenario.store, scenario.store,
          attempt -> Uni.createFrom().voidItem(), Scenario.CLOCK));
      assertNotNull(useCases.attemptDelivery(scenario.store, scenario.store,
          scenario.store, request -> Uni.createFrom().nullItem(),
          Scenario.CLOCK, new InMemoryWorkspaceClosures(),
          new StubWorkspaceStatus()));
      assertNotNull(useCases.shutDownWorkspace(
          new InMemoryWorkspaceClosures(), new InMemoryInboundIntegrations(),
          new InMemoryMachineClients(), scenario.store, Scenario.CLOCK));
      assertNotNull(useCases.sweepDueDeliveries(scenario.store,
          attempt -> Uni.createFrom().voidItem(), Scenario.CLOCK));
    } finally {
      vertx.close();
    }
  }
}
