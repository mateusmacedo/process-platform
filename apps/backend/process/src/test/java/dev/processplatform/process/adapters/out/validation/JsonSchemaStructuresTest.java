package dev.processplatform.process.adapters.out.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.SchemaConversion;

class JsonSchemaStructuresTest {

  private final JsonSchemaStructures structures = new JsonSchemaStructures();

  @Test
  void convertsTheTextOfTheFile() {
    SchemaConversion conversion = structures.convert(
        "{\"type\":\"object\",\"properties\":{\"a\":{\"type\":\"string\"}}}");

    assertEquals(
        List.of(ActivityField.of("a", "", ActivityField.Type.TEXT, false)),
        conversion.structure().fields());
  }

  @Test
  void refusesTheFileAsAnInvalidInputWithTheReason() {
    ProcessError refusal = assertThrows(ProcessError.class,
        () -> structures.convert("{"));

    assertEquals(ProcessError.Code.INVALID_INPUT, refusal.code());
    assertEquals("O arquivo não é um JSON válido.", refusal.getMessage());
  }
}
