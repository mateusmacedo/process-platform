package dev.processplatform.integration.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.IntegrationError.FieldRefusal;

class WebhookDefinitionTest {

  private static final String URL = "https://hooks.example.com/in";

  @Test
  void keepsTheNameTrimmedAndTheEventsSorted() {
    WebhookDefinition definition = WebhookDefinition.of("  Financeiro  ", URL,
        List.of("run.closed.v1", "card.created.v1"), true, false);

    assertEquals("Financeiro", definition.name());
    assertEquals(List.of(WebhookEvent.CARD_CREATED, WebhookEvent.RUN_CLOSED),
        List.copyOf(definition.events()));
    assertTrue(definition.enabled());
  }

  @Test
  void duplicatedEventsCountOnce() {
    WebhookDefinition definition = WebhookDefinition.of("A", URL,
        List.of("card.moved.v1", "card.moved.v1"), false, false);

    assertEquals(1, definition.events().size());
    assertFalse(definition.enabled());
  }

  @Test
  void refusesBlankNameWithTheNameField() {
    assertFieldRefused(() -> WebhookDefinition.of(" ", URL,
        List.of("card.created.v1"), true, false), "name");
  }

  @Test
  void refusesNullNameWithTheNameField() {
    assertFieldRefused(() -> WebhookDefinition.of(null, URL,
        List.of("card.created.v1"), true, false), "name");
  }

  @Test
  void refusesNameOverTheLimit() {
    String longName = "n".repeat(WebhookDefinition.MAX_NAME_LENGTH + 1);

    assertFieldRefused(() -> WebhookDefinition.of(longName, URL,
        List.of("card.created.v1"), true, false), "name");
  }

  @Test
  void refusesNameWithControlCharacters() {
    assertFieldRefused(() -> WebhookDefinition.of("linha\nnova", URL,
        List.of("card.created.v1"), true, false), "name");
  }

  @Test
  void refusesMissingEvents() {
    assertFieldRefused(() -> WebhookDefinition.of("A", URL, null, true,
        false), "events");
    assertFieldRefused(() -> WebhookDefinition.of("A", URL, List.of(), true,
        false), "events");
  }

  @Test
  void refusesUnknownEvents() {
    assertFieldRefused(() -> WebhookDefinition.of("A", URL,
        List.of("card.deleted.v1"), true, false), "events");
  }

  @Test
  void refusesMissingEnabledFlag() {
    assertFieldRefused(() -> WebhookDefinition.of("A", URL,
        List.of("card.created.v1"), null, false), "enabled");
  }

  @Test
  void reportsEveryFieldRefusedAtOnce() {
    List<String> unknownEvents = List.of("nope");
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> WebhookDefinition.of("", URL, unknownEvents, null, false));

    assertEquals(IntegrationError.Code.WEBHOOK_INVALID, error.code());
    assertEquals(3, error.fields().size());
  }

  @Test
  void aBadDestinationIsRefusedAsInvalidDestination() {
    List<String> events = List.of("card.created.v1");
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> WebhookDefinition.of("A", "http://x.example.com", events, true,
            false));

    assertEquals(IntegrationError.Code.INVALID_DESTINATION, error.code());
  }

  @Test
  void fingerprintChangesWhenAnyFieldChanges() {
    WebhookDefinition base = WebhookDefinition.of("A", URL,
        List.of("card.created.v1"), true, false);
    WebhookDefinition renamed = WebhookDefinition.of("B", URL,
        List.of("card.created.v1"), true, false);

    assertEquals(base.fingerprint("op", "t"), base.fingerprint("op", "t"));
    assertNotEquals(base.fingerprint("op", "t"),
        renamed.fingerprint("op", "t"));
    assertNotEquals(base.fingerprint("op", "t"),
        base.fingerprint("op", "outro"));
  }

  private static void assertFieldRefused(Runnable definition, String field) {
    IntegrationError error = assertThrows(IntegrationError.class,
        definition::run);

    assertEquals(IntegrationError.Code.WEBHOOK_INVALID, error.code());
    List<String> names = error.fields().stream().map(FieldRefusal::name)
        .toList();
    assertTrue(names.contains(field), names::toString);
  }
}
