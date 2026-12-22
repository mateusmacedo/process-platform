package dev.processplatform.integration.persistence;

import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WebhookId;

class IntegrationTableTest {

  private static final WebhookId WEBHOOK = new WebhookId("sub-1");

  @Test
  void keysStartWithTheWorkspace() {
    assertEquals("WS#w-1", IntegrationTable.workspacePartition(WORKSPACE));
    assertEquals("WS#w-1#SUB#sub-1",
        IntegrationTable.deliveryPartition(WORKSPACE, WEBHOOK));
    assertEquals("SUB#sub-1", IntegrationTable.subscriptionSort(WEBHOOK));
    assertEquals("DLV#1-dlv",
        IntegrationTable.deliverySort(new DeliveryId("1-dlv")));
    assertEquals("RCPT#p-1#key-1", IntegrationTable.receiptSort(
        new PersonId("p-1"), new IdempotencyKey("key-1")));
  }

  @Test
  void instantsSortAsTheyHappen() {
    assertEquals("2026-12-17T12:00:00.000Z", IntegrationTable.instant(NOW));
    assertEquals("9", IntegrationTable.number(9).n());
    assertEquals("x", IntegrationTable.text("x").s());
    assertEquals("y", IntegrationTable.key("p", "y").get("sk").s());
  }

  @Test
  void theSecretPrefixMustEndWithASlash() {
    assertThrows(IllegalArgumentException.class,
        () -> new WebhookSecretPrefix("process-platform/local"));
    assertThrows(IllegalArgumentException.class,
        () -> new WebhookSecretPrefix(" "));
    assertThrows(NullPointerException.class,
        () -> new WebhookSecretPrefix(null));
  }

  @Test
  void theSecretNameJoinsWorkspaceAndSubscription() {
    WebhookSecretPrefix prefix = new WebhookSecretPrefix(
        "process-platform/local/integration/webhooks/");

    assertEquals("process-platform/local/integration/webhooks/w-1/sub-1",
        prefix.nameOf(WORKSPACE, WEBHOOK));
  }

  @Test
  void theTableNameIsRequired() {
    assertThrows(IllegalArgumentException.class, () -> new TableName(" "));
    assertThrows(NullPointerException.class, () -> new TableName(null));
    assertEquals("integration", new TableName("integration").value());
  }
}
