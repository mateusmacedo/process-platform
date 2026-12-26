package dev.processplatform.integration.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;

/** A publicação de um sinal do processo pela entrada externa. */
class InboundSignalPublicationTest {

  private static InboundPayload parse(Map<String, ?> body) {
    return InboundPayload.parse(InboundKind.PUBLISH_SIGNAL, body);
  }

  private static List<String> refused(Map<String, ?> body) {
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> parse(body));
    return error.fields().stream().map(IntegrationError.FieldRefusal::name)
        .toList();
  }

  @Test
  void acceptsTheSignalNameAndTheValuesTheRunReads() {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("motivo", "chuva");
    values.put("saldo", 2);
    values.put("urgente", true);
    values.put("nota", null);
    values.put("itens", List.of("a", 1));
    values.put("linhas", List.of(Map.of("sku", "a", "ok", false)));

    InboundPayload payload = parse(
        Map.of("signalName", "parada", "values", values));

    assertEquals(values, payload.values());
    assertEquals("parada", payload.summary());
    assertEquals("run.signal-publication-requested.v1",
        payload.messageType());
  }

  @Test
  void theValuesAreOptional() {
    assertEquals(Map.of(), parse(Map.of("signalName", "parada")).values());
  }

  @Test
  void requiresTheSignalName() {
    assertEquals(List.of("signalName"), refused(Map.of()));
    assertEquals(List.of("signalName"),
        refused(Map.of("signalName", "x".repeat(501))));
  }

  @Test
  void refusesFieldsOfTheOtherKinds() {
    assertEquals(List.of("runId"),
        refused(Map.of("signalName", "parada", "runId", "r-1")));
  }

  @Test
  void refusesValuesTheRunCannotRead() {
    assertEquals(List.of("values"),
        refused(Map.of("signalName", "parada", "values", "texto")));
    Map<String, Object> values = new HashMap<>();
    values.put("matriz", List.of(List.of(1)));
    assertEquals(List.of("values.matriz"),
        refused(Map.of("signalName", "parada", "values", values)));
    assertEquals(List.of("values.b"), refused(Map.of("signalName", "parada",
        "values", Map.of("b", List.of(Map.of("c", List.of(List.of())))))));
  }

  @Test
  void acceptsTheListOfMarksAndTheListInsideAnItem() {
    Map<String, Object> values = Map.of("a", List.of(true), "b",
        List.of(Map.of("c", List.of())));

    assertEquals(values,
        parse(Map.of("signalName", "parada", "values", values)).values());
  }

  @Test
  void theFingerprintTellsTheValuesApart() {
    String text = parse(
        Map.of("signalName", "parada", "values", Map.of("a", "1")))
        .fingerprint();
    String number = parse(
        Map.of("signalName", "parada", "values", Map.of("a", 1)))
        .fingerprint();
    String nested = parse(Map.of("signalName", "parada", "values",
        Map.of("a", List.of(Map.of("b", "1"))))).fingerprint();

    assertNotEquals(text, number);
    assertNotEquals(text, nested);
  }

  @Test
  void thePublicationHasNoBoardTarget() {
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> InboundDefinition.of("Avisos", InboundKind.PUBLISH_SIGNAL, "b-1",
            null, true));

    assertEquals(List.of("target"),
        error.fields().stream().map(IntegrationError.FieldRefusal::name)
            .toList());
    assertEquals(null, InboundDefinition
        .of("Avisos", InboundKind.PUBLISH_SIGNAL, null, null, true).target()
        .boardId());
  }

  @Test
  void theMessageCarriesTheSignalAndItsValues() {
    ActiveInboundClient integration = new ActiveInboundClient(
        new WorkspaceId("w-1"), new IntegrationId("int-1"), "Avisos",
        InboundKind.PUBLISH_SIGNAL, new InboundTarget(null, null));

    InboundMessage message = InboundMessage.of(integration,
        new SenderKey("k-1"),
        parse(Map.of("signalName", "parada", "values", Map.of("a", 1))),
        "req-1", Instant.parse("2026-12-24T12:00:00Z"));

    assertEquals("int-1", message.aggregateId());
    assertEquals(Map.of("workspaceId", "w-1", "integrationId", "int-1",
        "integrationName", "Avisos", "senderKey", "k-1", "signalName",
        "parada"), message.body());
    assertEquals(Optional.of(Map.of("a", 1)), message.values());
  }
}
