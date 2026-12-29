package dev.processplatform.integration.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.integration.core.IntegrationError;

class ValueTypesTest {

  @Test
  void identifiersAcceptPlainText() {
    assertEquals("w-1", new WorkspaceId("w-1").value());
    assertEquals("sub-1", new WebhookId("sub-1").value());
    assertEquals("p-1", new PersonId("p-1").value());
  }

  @ParameterizedTest
  @ValueSource(strings = {" ", "a#b", "a b", "a\tb", "a\nb"})
  void identifiersRefuseSeparatorsAndSpaces(String value) {
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> new WorkspaceId(value));

    assertEquals(IntegrationError.Code.INVALID_INPUT, error.code());
  }

  @Test
  void identifiersRefuseMissingAndLongValues() {
    assertThrows(IntegrationError.class, () -> new WebhookId(null));
    String tooLong = "x".repeat(129);
    assertThrows(IntegrationError.class, () -> new WebhookId(tooLong));
    assertEquals(128, new WebhookId("x".repeat(128)).value().length());
  }

  @Test
  void idempotencyKeyAcceptsVisibleAsciiUpToTheLimit() {
    assertEquals("chave-1", new IdempotencyKey("chave-1").value());
    assertEquals(128, new IdempotencyKey("k".repeat(128)).value().length());
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "com espaço"})
  void idempotencyKeyRefusesEmptyAndNonAsciiValues(String value) {
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> new IdempotencyKey(value));

    assertEquals(IntegrationError.Code.INVALID_INPUT, error.code());
  }

  @Test
  void idempotencyKeyRefusesAKeyOverTheLimit() {
    String tooLong = "k".repeat(129);
    assertThrows(IntegrationError.class, () -> new IdempotencyKey(tooLong));
  }

  @Test
  void idempotencyKeyRefusesNull() {
    assertThrows(IntegrationError.class, () -> new IdempotencyKey(null));
  }

  @Test
  void eventsResolveByTypeAndVersion() {
    assertEquals(WebhookEvent.CARD_MOVED,
        WebhookEvent.of("card.moved.v1").orElseThrow());
    assertTrue(WebhookEvent.of("card.moved.v2").isEmpty());
    assertEquals("run.closed.v1", WebhookEvent.RUN_CLOSED.value());
  }

  @Test
  void theSentMessageIsPublicUnderANameOfItsOwn() {
    assertEquals("message.sent.v1", WebhookEvent.MESSAGE_SENT.value());
    assertEquals(WebhookEvent.MESSAGE_SENT,
        WebhookEvent.of("message.sent.v1").orElseThrow());
    assertTrue(WebhookEvent.of("run.message-sent.v1").isEmpty());
  }

  @Test
  void theEventsOfTheBusResolveByTheTypeTheProducerPublishes() {
    assertEquals(WebhookEvent.CARD_MOVED,
        WebhookEvent.ofBusType("card.moved.v1").orElseThrow());
    assertEquals(WebhookEvent.MESSAGE_SENT,
        WebhookEvent.ofBusType("run.message-sent.v1").orElseThrow());
    assertTrue(WebhookEvent.ofBusType("message.sent.v1").isEmpty());
  }

  @Test
  void deliveryStatesRoundTripAndOnlyPendingAndInProgressAreOpen() {
    for (DeliveryState state : DeliveryState.values()) {
      assertEquals(state, DeliveryState.of(state.value()));
    }
    assertTrue(DeliveryState.PENDING.isOpen());
    assertTrue(DeliveryState.IN_PROGRESS.isOpen());
    assertFalse(DeliveryState.DELIVERED.isOpen());
    assertFalse(DeliveryState.FAILED.isOpen());
    assertThrows(IntegrationError.class,
        () -> DeliveryState.of("desconhecido"));
  }

  @Test
  void permissionResolvesByItsCode() {
    assertEquals(IntegrationPermission.MANAGE_WORKSPACE,
        IntegrationPermission.of("workspace:manage").orElseThrow());
    assertTrue(IntegrationPermission.of("processes:read").isEmpty());
    assertEquals("workspace:manage",
        IntegrationPermission.MANAGE_WORKSPACE.value());
  }

  @Test
  void grantsRequirePermissionThePersonHas() {
    WorkspaceGrants granted = new WorkspaceGrants(new WorkspaceId("w-1"),
        new PersonId("p-1"),
        EnumSet.of(IntegrationPermission.MANAGE_WORKSPACE));
    WorkspaceGrants none = new WorkspaceGrants(new WorkspaceId("w-1"),
        new PersonId("p-1"), Set.of());

    granted.require(IntegrationPermission.MANAGE_WORKSPACE);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> none.require(IntegrationPermission.MANAGE_WORKSPACE));
    assertEquals(IntegrationError.Code.FORBIDDEN, error.code());
  }

  @Test
  void receiptRefusesAnotherFingerprint() {
    IdempotencyReceipt receipt = IdempotencyReceipt.of(new WorkspaceId("w-1"),
        new PersonId("p-1"), new IdempotencyKey("k"), "abc", "sub-1",
        Instant.parse("2026-12-17T12:00:00Z"));

    receipt.requireSameRequest("abc");
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> receipt.requireSameRequest("outro"));
    assertEquals(IntegrationError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
    assertEquals(Instant.parse("2026-12-18T12:00:00Z"), receipt.expiresAt());
  }

  @Test
  void fingerprintIsStableAndSeparatesParts() {
    assertEquals(RequestFingerprint.of("a", "bc"),
        RequestFingerprint.of("a", "bc"));
    assertNotEquals(RequestFingerprint.of("ab", "c"),
        RequestFingerprint.of("a", "bc"));
    assertEquals(64, RequestFingerprint.of("x").length());
  }

  @Test
  void pageKeepsTheItemsAndTheCursor() {
    DeliveryPage page = new DeliveryPage(List.of(), "cursor");

    assertTrue(page.items().isEmpty());
    assertEquals("cursor", page.nextCursor());
  }
}
