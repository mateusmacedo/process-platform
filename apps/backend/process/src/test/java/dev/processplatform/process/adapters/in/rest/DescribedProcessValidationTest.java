package dev.processplatform.process.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.core.domain.model.GraphValidator;
import dev.processplatform.process.core.domain.model.ValidationIssue;

/**
 * O desenho que o painel monta ao aplicar a proposta do exemplo de referência
 * (o spec {@code materialize} prova a igualdade) é aceito pela validação
 * daqui, com a condição do ramo e a regra do campo.
 */
class DescribedProcessValidationTest {

  private final GraphValidator validator = new GraphValidator(
      new CelExpressionEngine());

  @Test
  void acceptsTheDescribedDesign() throws IOException {
    assertEquals(List.of(), errorsOf(described()));
  }

  @Test
  void refusesTheSameDesignWithAConditionOnDataThatDoesNotExist()
      throws IOException {
    JsonNode document = described();
    for (JsonNode node : document.at("/graph/nodes")) {
      for (JsonNode branch : node.at("/data/branches")) {
        if (branch.has("condition")) {
          ((ObjectNode) branch).put("condition",
              "etapas.informar_pedido.total > 1000");
        }
      }
    }

    assertEquals(1, errorsOf(document).size());
  }

  private List<ValidationIssue> errorsOf(JsonNode document) {
    return validator.validate(ProcessDocuments.graphOf(document)).stream()
        .filter(ValidationIssue::isError).toList();
  }

  private static JsonNode described() throws IOException {
    try (InputStream content = DescribedProcessValidationTest.class
        .getResourceAsStream("/conformance/described-process.json")) {
      return new ObjectMapper().readTree(content);
    }
  }
}
