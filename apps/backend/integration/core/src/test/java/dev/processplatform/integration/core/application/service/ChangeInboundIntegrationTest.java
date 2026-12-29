package dev.processplatform.integration.core.application.service;

import static dev.processplatform.integration.core.application.service.Scenario.ACTOR;
import static dev.processplatform.integration.core.application.service.Scenario.CLOCK;
import static dev.processplatform.integration.core.application.service.Scenario.KEY;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static dev.processplatform.integration.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.smallrye.mutiny.Uni;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.InboundDefinition;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;

class ChangeInboundIntegrationTest {

  private static final IntegrationId ID = new IntegrationId("int-1");

  private final Scenario scenario = new Scenario();
  private final InMemoryInboundIntegrations store = new InMemoryInboundIntegrations();

  private ChangeInboundIntegration useCase(Scenario from) {
    return new ChangeInboundIntegration(from.grants(), store, store, CLOCK);
  }

  private void seed(boolean removalPending) {
    InboundDefinition definition = InboundDefinition.of("Financeiro",
        InboundKind.CREATE_CARD, "board-1", "lane-1", true);
    InboundIntegration item = InboundIntegration.create(ID, WORKSPACE,
        definition, "client-1", ACTOR, CLOCK.instant());
    store.seed(removalPending ? item.markedForRemoval() : item);
  }

  private static ChangeInboundIntegration.Command command(String name,
      Boolean enabled, long revision) {
    return new ChangeInboundIntegration.Command(WORKSPACE, ID, KEY, name,
        enabled, revision);
  }

  @Test
  void changesTheNameAndKeepsKindAndTarget() {
    seed(false);

    InboundIntegration changed = useCase(scenario)
        .execute(command("Novo", false, 1)).await().indefinitely();

    assertEquals(2, changed.revision());
    assertEquals("Novo", changed.definition().name());
    assertEquals(false, changed.definition().enabled());
    assertEquals(InboundKind.CREATE_CARD, changed.definition().kind());
    assertEquals("board-1", changed.definition().target().boardId());
  }

  @Test
  void aRepeatedKeyReturnsTheCurrentIntegration() {
    seed(false);
    useCase(scenario).execute(command("Novo", false, 1)).await().indefinitely();

    InboundIntegration repeated = useCase(scenario)
        .execute(command("Novo", false, 1)).await().indefinitely();

    assertEquals(2, repeated.revision());
  }

  @Test
  void aStaleRevisionIsRejected() {
    seed(false);

    Uni<?> pending = useCase(scenario).execute(command("Novo", true, 4));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void anIntegrationInRemovalCannotChange() {
    seed(true);

    Uni<?> pending = useCase(scenario).execute(command("Novo", true, 1));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.INBOUND_INTEGRATION_REMOVAL_PENDING,
        error.code());
  }

  @Test
  void aMissingEnabledFlagIsRefused() {
    seed(false);

    Uni<?> pending = useCase(scenario).execute(command("Novo", null, 1));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.INBOUND_INTEGRATION_INVALID,
        error.code());
    assertEquals(1, error.fields().size());
  }

  @Test
  void anUnknownIntegrationIsNotFound() {
    Uni<?> pending = useCase(scenario).execute(command("Novo", true, 1));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.NOT_FOUND, error.code());
  }

  @Test
  void aPersonWithoutPermissionChangesNothing() {
    seed(false);
    Scenario withoutPermission = new Scenario(
        EnumSet.noneOf(IntegrationPermission.class));

    Uni<?> pending = useCase(withoutPermission)
        .execute(command("Novo", true, 1));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.FORBIDDEN, error.code());
    assertEquals(1, store.stored(ID).revision());
    assertTrue(store.stored(ID).definition().enabled());
  }
}
