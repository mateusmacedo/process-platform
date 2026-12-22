package dev.processplatform.process.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.NodeTypes;

class NodeTypesResponseTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  @Test
  void fixesTheCatalogWithThePortsAndTheFieldsOfEachKind()
      throws IOException {
    JsonNode actual = JSON.valueToTree(NodeTypesResponse.of(NodeTypes.all()));
    JsonNode expected;
    try (InputStream file = getClass()
        .getResourceAsStream("/node-types.json")) {
      expected = JSON.readTree(file);
    }

    assertEquals(JSON.writerWithDefaultPrettyPrinter()
        .writeValueAsString(expected),
        JSON.writerWithDefaultPrettyPrinter().writeValueAsString(actual));
  }
}
