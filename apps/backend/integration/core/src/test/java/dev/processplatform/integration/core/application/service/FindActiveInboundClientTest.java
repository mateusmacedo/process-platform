package dev.processplatform.integration.core.application.service;

import static dev.processplatform.integration.core.application.service.Scenario.ACTOR;
import static dev.processplatform.integration.core.application.service.Scenario.CLOCK;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.domain.model.ActiveInboundClient;
import dev.processplatform.integration.core.domain.model.InboundDefinition;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.IntegrationId;

class FindActiveInboundClientTest {

  private final InMemoryInboundIntegrations store = new InMemoryInboundIntegrations();

  private FindActiveInboundClient useCase() {
    return new FindActiveInboundClient(store);
  }

  private void seed(String id, boolean enabled, boolean removalPending) {
    InboundDefinition definition = InboundDefinition.of("Financeiro",
        InboundKind.CREATE_CARD, "board-1", "lane-1", enabled);
    InboundIntegration item = InboundIntegration.create(new IntegrationId(id),
        WORKSPACE, definition, "client-" + id, ACTOR, CLOCK.instant());
    store.seed(removalPending ? item.markedForRemoval() : item);
  }

  private Optional<ActiveInboundClient> find(String clientId) {
    return useCase().execute(clientId).await().indefinitely();
  }

  @Test
  void returnsTheActiveIntegrationOfTheClient() {
    seed("int-1", true, false);

    Optional<ActiveInboundClient> active = find("client-int-1");

    assertTrue(active.isPresent());
    assertEquals("int-1", active.get().id().value());
    assertEquals(InboundKind.CREATE_CARD, active.get().kind());
    assertEquals("board-1", active.get().target().boardId());
  }

  @Test
  void aDisabledIntegrationIsNotActive() {
    seed("int-1", false, false);

    assertFalse(find("client-int-1").isPresent());
  }

  @Test
  void anIntegrationInRemovalIsNotActive() {
    seed("int-1", true, true);

    assertFalse(find("client-int-1").isPresent());
  }

  @Test
  void anUnknownClientIsEmpty() {
    assertFalse(find("client-missing").isPresent());
  }

  @Test
  void aBlankClientIdIsEmptyWithoutLookingUp() {
    assertFalse(find(" ").isPresent());
    assertFalse(find(null).isPresent());
  }
}
