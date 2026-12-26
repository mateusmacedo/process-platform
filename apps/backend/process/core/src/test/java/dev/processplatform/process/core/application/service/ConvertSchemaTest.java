package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.WS;
import static dev.processplatform.process.core.application.service.Scenario.await;
import static dev.processplatform.process.core.application.service.Scenario.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.port.out.SchemaConverter;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.SchemaConversion;

class ConvertSchemaTest {

  private static final SchemaConversion CONVERTED = new SchemaConversion(
      new ItemDeclaration.Structure(List.of()), false, null, List.of());

  private final Scenario scenario = new Scenario();
  private final List<String> received = new ArrayList<>();
  private final SchemaConverter converter = schema -> {
    received.add(schema);
    return CONVERTED;
  };

  @Test
  void convertsTheSchemaForWhoCanOnlyReadProcesses() {
    FakeGrants reader = new FakeGrants().allow(WS, ProcessPermission.READ);

    SchemaConversion conversion = await(new ConvertSchema(reader, converter)
        .execute(new ConvertSchema.Command(WS, "{}")));

    assertSame(CONVERTED, conversion);
    assertEquals(List.of("{}"), received);
  }

  @Test
  void refusesWhoCannotReadProcessesWithoutReadingTheSchema() {
    FakeGrants manager = new FakeGrants().allow(WS,
        ProcessPermission.MANAGE_WORKSPACE);

    assertEquals(ProcessError.Code.FORBIDDEN,
        failureOf(new ConvertSchema(manager, converter)
            .execute(new ConvertSchema.Command(WS, "{}"))));
    assertTrue(received.isEmpty());
  }

  @Test
  void refusesTheSchemaThatTheConverterRefuses() {
    SchemaConverter refusing = schema -> {
      throw ProcessError.invalidInput("O arquivo não é um JSON válido.");
    };

    assertEquals(ProcessError.Code.INVALID_INPUT,
        failureOf(new ConvertSchema(scenario.grants, refusing)
            .execute(new ConvertSchema.Command(WS, "x"))));
  }
}
