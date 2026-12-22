package dev.processplatform.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.node.ObjectNode;

class ContractSchemasTest {

  private final ContractSchemas schemas = new ContractSchemas();

  @Test
  void findsTheSchemasCopiedFromTheContracts() {
    assertTrue(ContractSchemas.exists("run.start-requested.v1"));
    assertTrue(ContractSchemas.exists("card.moved.v1"));
    assertTrue(ContractSchemas.exists("task.dispatched.v1"));
  }

  @Test
  void hasNoSchemaForAnInternalFact() {
    assertFalse(ContractSchemas.exists("column.locked.v1"));
    assertFalse(ContractSchemas.exists("run.cancel-requested.v1"));
  }

  @Test
  void neverLooksOutsideTheFolderOfTheSchemas() {
    assertFalse(ContractSchemas.exists(""));
    assertFalse(ContractSchemas.exists("../schemas/card.moved.v1"));
    assertFalse(ContractSchemas.exists("..card.moved.v1"));
    assertFalse(ContractSchemas.exists("Card.moved.v1"));
    assertFalse(ContractSchemas.exists("card_moved.v1"));
  }

  @Test
  void acceptsAMessageInTheFormOfTheSchema() {
    ObjectNode message = Samples.start().message().orElseThrow();

    assertEquals(List.of(),
        schemas.refusals("run.start-requested.v1", message));
  }

  @Test
  void describesWhatTheSchemaRefusesWithoutTheValues() {
    ObjectNode message = Samples.start("{\"runId\":7}").message()
        .orElseThrow();

    List<String> refusals = schemas.refusals("run.start-requested.v1",
        message);

    assertTrue(refusals.contains("required at /body (cardId)"),
        refusals.toString());
    assertTrue(refusals.contains("type at /body/runId"), refusals.toString());
  }

  @Test
  void pointsAtTheRootForAFieldMissingFromTheEnvelope() {
    ObjectNode message = Samples.start().message().orElseThrow();
    message.remove("actor");

    assertEquals(List.of("required at / (actor)"),
        schemas.refusals("run.start-requested.v1", message));
  }

  @Test
  void refusesToValidateATypeWithoutSchema() {
    ObjectNode message = Samples.cancel().message().orElseThrow();

    assertThrows(IllegalArgumentException.class,
        () -> schemas.refusals("run.cancel-requested.v1", message));
  }
}
