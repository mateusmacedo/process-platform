package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class RunKeyTypeTest {

  private static RunKeyType typed(String type) {
    return RunKeyType.of(CorrelationGraphs.property("p", null, type),
        CorrelationGraphs.declarations());
  }

  @Test
  void namesTheSimpleTypesAsTheDocumentDoes() {
    assertEquals(Optional.of(ActivityField.Type.TEXT),
        RunKeyType.simpleOf("text"));
    assertEquals(Optional.of(ActivityField.Type.NUMBER),
        RunKeyType.simpleOf("number"));
    assertEquals(Optional.of(ActivityField.Type.DATE),
        RunKeyType.simpleOf("date"));
    assertEquals(Optional.of(ActivityField.Type.BOOLEAN),
        RunKeyType.simpleOf("boolean"));
    assertEquals(Optional.empty(), RunKeyType.simpleOf("item-pago"));
    assertEquals(Optional.empty(), RunKeyType.simpleOf(null));
  }

  @Test
  void aSimpleTypeOnlyTakesItsOwnValues() {
    assertEquals(7.0, typed("number").fit(7));
    assertNull(typed("number").fit("7"));
    assertEquals("7", typed(" text ").fit("7"));
    assertNull(typed("text").fit(7));
    assertEquals("2026-12-25", typed("date").fit("2026-12-25"));
    assertNull(typed("date").fit("2026-02-31"));
    assertEquals(true, typed("boolean").fit(true));
  }

  @Test
  void aPropertyWithoutAKnownTypeTakesAnySimpleValue() {
    for (String type : new String[]{null, " ", "nada"}) {
      assertEquals(RunKeyType.ANY, typed(type));
    }
    assertEquals("A", RunKeyType.ANY.fit("A"));
    assertEquals(7.0, RunKeyType.ANY.fit(7));
    assertEquals(false, RunKeyType.ANY.fit(false));
    assertNull(RunKeyType.ANY.fit(List.of("A")));
    assertNull(RunKeyType.ANY.fit(Double.NaN));
  }

  @Test
  void aBlankTextIsNoValue() {
    assertNull(RunKeyType.ANY.fit(" "));
    assertNull(typed("text").fit(""));
  }

  @Test
  void aStructureTakesAnObjectWithItsFields() {
    RunKeyType order = typed("item-pedido");

    assertEquals(Map.of("numero", 7.0, "cliente", "Ana"), order.fit(
        Map.of("numero", 7, "cliente", "Ana", "sobra", 1)));
    assertEquals(Map.of("numero", 7.0), order.fit(Map.of("numero", 7)));
  }

  @Test
  void aStructureRefusesWhatIsMissingWrongOrNotAnObject() {
    RunKeyType order = typed("item-pedido");
    RunKeyType payment = typed("item-pago");
    Map<String, Object> withNull = new HashMap<>();
    withNull.put("codigo", null);

    assertNull(order.fit(Map.of("cliente", "Ana")));
    assertNull(order.fit(Map.of("numero", 7, "cliente", 1)));
    assertNull(order.fit("7"));
    assertNull(payment.fit(Map.of()));
    assertNull(payment.fit(withNull));
  }
}
