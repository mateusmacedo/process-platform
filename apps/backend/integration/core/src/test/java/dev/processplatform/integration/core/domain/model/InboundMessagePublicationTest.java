package dev.processplatform.integration.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;

/** A publicação de uma mensagem do processo pela entrada externa. */
class InboundMessagePublicationTest {

  private static final String NAME = "pedido.recebido";

  private static InboundPayload parse(Map<String, ?> body) {
    return InboundPayload.parse(InboundKind.PUBLISH_MESSAGE, body);
  }

  private static List<String> refused(Map<String, ?> body) {
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> parse(body));
    return error.fields().stream().map(IntegrationError.FieldRefusal::name)
        .toList();
  }

  @Test
  void acceptsTheMessageNameAndTheValuesTheRunReads() {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("numero", 7);
    values.put("cliente", "Ana");
    values.put("nota", null);
    values.put("linhas", List.of(Map.of("sku", "a", "ok", false)));

    InboundPayload payload = parse(
        Map.of("messageName", NAME, "values", values));

    assertEquals(values, payload.values());
    assertEquals(NAME, payload.summary());
    assertEquals("run.message-publication-requested.v1",
        payload.messageType());
  }

  @Test
  void theValuesAreOptional() {
    assertEquals(Map.of(), parse(Map.of("messageName", NAME)).values());
  }

  @Test
  void requiresAShortMessageName() {
    IntegrationError missing = assertThrows(IntegrationError.class,
        () -> parse(Map.of()));

    assertEquals("messageName", missing.fields().get(0).name());
    assertEquals(List.of("messageName"),
        refused(Map.of("messageName", "x".repeat(501))));
  }

  @Test
  void refusesTheNameOfTheSignalAndTheValuesTheRunCannotRead() {
    assertEquals(List.of("signalName"),
        refused(Map.of("messageName", NAME, "signalName", "parada")));
    assertEquals(List.of("values"),
        refused(Map.of("messageName", NAME, "values", "texto")));
    assertEquals(List.of("values.arquivo"), refused(Map.of("messageName",
        NAME, "values", Map.of("arquivo", Map.of("key", "k")))));
  }

  @Test
  void theFingerprintTellsTheMessageFromTheSignalAndTheValuesApart() {
    String message = parse(Map.of("messageName", NAME)).fingerprint();
    String signal = InboundPayload.parse(InboundKind.PUBLISH_SIGNAL,
        Map.of("signalName", NAME)).fingerprint();
    String loaded = parse(
        Map.of("messageName", NAME, "values", Map.of("numero", 7)))
        .fingerprint();

    assertNotEquals(message, signal);
    assertNotEquals(message, loaded);
  }

  @Test
  void thePublicationHasNoBoardTarget() {
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> InboundDefinition.of("Pedidos", InboundKind.PUBLISH_MESSAGE,
            "b-1", null, true));

    assertEquals("target", error.fields().get(0).name());
    assertEquals("Publicar mensagem não aceita quadro nem coluna.",
        error.fields().get(0).message());
    assertNull(InboundDefinition
        .of("Pedidos", InboundKind.PUBLISH_MESSAGE, null, null, true)
        .target().boardId());
  }

  @Test
  void theCommandCarriesTheMessageAndItsValues() {
    ActiveInboundClient integration = new ActiveInboundClient(
        new WorkspaceId("w-1"), new IntegrationId("int-1"), "Pedidos",
        InboundKind.PUBLISH_MESSAGE, new InboundTarget(null, null));

    InboundMessage message = InboundMessage.of(integration,
        new SenderKey("k-1"),
        parse(Map.of("messageName", NAME, "values", Map.of("numero", 7))),
        "req-1", Instant.parse("2026-12-24T12:00:00Z"));

    assertEquals("int-1", message.aggregateId());
    assertEquals(Map.of("workspaceId", "w-1", "integrationId", "int-1",
        "integrationName", "Pedidos", "senderKey", "k-1", "messageName",
        NAME), message.body());
    assertEquals(Optional.of(Map.of("numero", 7)), message.values());
  }
}
