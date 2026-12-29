package dev.processplatform.integration.core.application.service;

import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static dev.processplatform.integration.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.smallrye.mutiny.Uni;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.DeliveryPage;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookEvent;
import dev.processplatform.integration.core.domain.model.WebhookId;

class ListDeliveriesTest {

  private static final WebhookId WEBHOOK = new WebhookId("sub-1");

  private final Scenario scenario = new Scenario();

  private ListDeliveries useCase(Scenario over) {
    return new ListDeliveries(over.grants(), over.store, over.store);
  }

  private void seedDeliveries(int count) {
    scenario.store.seed(Scenario.subscription(WEBHOOK, 1));
    for (int index = 1; index <= count; index++) {
      scenario.store.seed(WebhookDelivery.pending(
          new DeliveryId(String.format("%013d-%04d", NOW.toEpochMilli(),
              index)),
          WORKSPACE, WEBHOOK, "evt-" + index, WebhookEvent.CARD_CREATED,
          NOW, "{}", NOW));
    }
  }

  @Test
  void listsTheNewestDeliveryFirst() {
    seedDeliveries(3);

    DeliveryPage page = useCase(scenario).execute(new ListDeliveries.Command(
        WORKSPACE, WEBHOOK, null)).await().indefinitely();

    assertEquals(3, page.items().size());
    assertTrue(page.items().get(0).id().value().endsWith("0003"));
    assertEquals("", page.nextCursor());
  }

  @Test
  void pagesWithTheCursorWhenThereAreMoreDeliveries() {
    seedDeliveries(ListDeliveries.PAGE_SIZE + 1);
    ListDeliveries list = useCase(scenario);

    DeliveryPage first = list.execute(new ListDeliveries.Command(WORKSPACE,
        WEBHOOK, null)).await().indefinitely();
    DeliveryPage second = list.execute(new ListDeliveries.Command(WORKSPACE,
        WEBHOOK, first.nextCursor())).await().indefinitely();

    assertEquals(ListDeliveries.PAGE_SIZE, first.items().size());
    assertEquals(1, second.items().size());
    assertEquals("", second.nextCursor());
  }

  @Test
  void unknownSubscriptionIsNotFound() {
    Uni<?> pending = useCase(scenario)
        .execute(new ListDeliveries.Command(WORKSPACE, WEBHOOK, null));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.NOT_FOUND, error.code());
  }

  @Test
  void refusesWithoutManagePermission() {
    Scenario withoutPermission = new Scenario(EnumSet.noneOf(
        IntegrationPermission.class));

    Uni<?> pending = useCase(withoutPermission)
        .execute(new ListDeliveries.Command(WORKSPACE, WEBHOOK, null));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.FORBIDDEN, error.code());
  }
}
