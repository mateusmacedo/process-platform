package dev.processplatform.integration.core.application.service;

import static dev.processplatform.integration.core.application.service.Scenario.ACTOR;
import static dev.processplatform.integration.core.application.service.Scenario.CLOCK;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static dev.processplatform.integration.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.smallrye.mutiny.Uni;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.InboundDefinition;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;

class ListInboundIntegrationsTest {

  private final InMemoryInboundIntegrations store = new InMemoryInboundIntegrations();

  @Test
  void listsTheIntegrationsOfTheWorkspace() {
    InboundDefinition definition = InboundDefinition.of("Pipeline",
        InboundKind.SIGNAL_RUN, null, null, true);
    store.seed(InboundIntegration.create(new IntegrationId("int-1"), WORKSPACE,
        definition, "client-1", ACTOR, CLOCK.instant()));

    int count = new ListInboundIntegrations(new Scenario().grants(), store)
        .execute(WORKSPACE).await().indefinitely().size();

    assertEquals(1, count);
  }

  @Test
  void aPersonWithoutPermissionListsNothing() {
    Scenario withoutPermission = new Scenario(
        EnumSet.noneOf(IntegrationPermission.class));

    Uni<?> pending = new ListInboundIntegrations(withoutPermission.grants(),
        store).execute(WORKSPACE);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.FORBIDDEN, error.code());
  }
}
