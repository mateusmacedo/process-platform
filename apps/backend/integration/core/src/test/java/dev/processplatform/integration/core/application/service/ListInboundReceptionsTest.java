package dev.processplatform.integration.core.application.service;

import static dev.processplatform.integration.core.application.service.Scenario.CLOCK;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static dev.processplatform.integration.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.smallrye.mutiny.Uni;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.InboundDefinition;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.InboundReception;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;

class ListInboundReceptionsTest {

  private static final IntegrationId ID = new IntegrationId("int-1");

  private final Scenario scenario = new Scenario();
  private final InMemoryInboundIntegrations store = new InMemoryInboundIntegrations();
  private final InMemoryInboundReceptions receptions = new InMemoryInboundReceptions();

  private ListInboundReceptions useCase(Scenario from) {
    return new ListInboundReceptions(from.grants(), store, receptions);
  }

  private void recordThreeAndSeedIntegration() {
    InboundDefinition definition = InboundDefinition.of("Financeiro",
        InboundKind.SIGNAL_RUN, null, null, true);
    store.seed(InboundIntegration.create(ID, WORKSPACE, definition, "client-1",
        Scenario.ACTOR, CLOCK.instant()));
    for (int index = 1; index <= 3; index++) {
      receptions.save(WORKSPACE, ID, new InboundReception(CLOCK.instant(),
          "sender-" + index, InboundReception.Outcome.ACCEPTED, null))
          .await().indefinitely();
    }
  }

  @Test
  void pagesFromTheNewestReception() {
    recordThreeAndSeedIntegration();

    var firstPage = useCase(scenario)
        .execute(new ListInboundReceptions.Command(WORKSPACE, ID, 2, null))
        .await().indefinitely();
    var secondPage = useCase(scenario)
        .execute(new ListInboundReceptions.Command(WORKSPACE, ID, 2,
            firstPage.nextCursor()))
        .await().indefinitely();

    assertEquals(2, firstPage.items().size());
    assertEquals("sender-3", firstPage.items().get(0).senderKey());
    assertEquals("2", firstPage.nextCursor());
    assertEquals(1, secondPage.items().size());
    assertEquals("sender-1", secondPage.items().get(0).senderKey());
    assertNull(secondPage.nextCursor());
  }

  @Test
  void aPageSizeOutOfRangeIsRefused() {
    recordThreeAndSeedIntegration();

    Uni<?> empty = useCase(scenario)
        .execute(new ListInboundReceptions.Command(WORKSPACE, ID, 0, null));
    Uni<?> aboveTheLimit = useCase(scenario)
        .execute(new ListInboundReceptions.Command(WORKSPACE, ID, 101, null));

    IntegrationError zero = assertThrows(IntegrationError.class,
        () -> awaitResult(empty));
    IntegrationError tooLarge = assertThrows(IntegrationError.class,
        () -> awaitResult(aboveTheLimit));

    assertEquals(IntegrationError.Code.INVALID_INPUT, zero.code());
    assertEquals(IntegrationError.Code.INVALID_INPUT, tooLarge.code());
  }

  @Test
  void anUnknownIntegrationIsNotFound() {
    Uni<?> pending = useCase(scenario)
        .execute(new ListInboundReceptions.Command(WORKSPACE, ID, 10, null));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.NOT_FOUND, error.code());
  }

  @Test
  void aPersonWithoutPermissionReadsNothing() {
    recordThreeAndSeedIntegration();
    Scenario withoutPermission = new Scenario(
        EnumSet.noneOf(IntegrationPermission.class));

    Uni<?> pending = useCase(withoutPermission)
        .execute(new ListInboundReceptions.Command(WORKSPACE, ID, 10, null));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.FORBIDDEN, error.code());
  }
}
