package dev.processplatform.process.cel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.FormVisibility;
import dev.processplatform.process.graph.domain.model.GroupCells;
import dev.processplatform.process.graph.domain.model.GroupRows;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Checked;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Comparison;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Operator;

/** A regra de linha do grupo, calculada pelo motor de verdade. */
class GroupRowRulesTest {

  private final ExpressionEngine engine = new CelExpressionEngine();

  private static StepField required(String id, String label, String type,
      String key, String visibleWhen) {
    return new StepField(id, label, type, true, null, key, null, null,
        visibleWhen);
  }

  private static StepField text(String id, String label, String key) {
    return StepField.of(id, label, StepField.TEXT).withKey(key);
  }

  private static final StepField KIND = text("f1", "Tipo", "tipo");

  private static final StepField MEMBERS = StepField
      .of("g", "Sócios", StepField.GROUP).withKey("socios")
      .withFields(List.of(text("s1", "Papel", "papel"),
          required("s2", "CNPJ", StepField.TEXT, "cnpj",
              "linha.papel == \"PJ\""),
          text("s3", "Nota", "nota")
              .withVisibleWhen("formulario.tipo == \"X\""),
          text("s4", "Filial", "filial")
              .withVisibleWhen("linha.cnpj != \"\"")));

  private static final List<StepField> FORM = List.of(KIND, MEMBERS);

  private GroupRows read(Map<String, Object> values) {
    FormVisibility.View view = FormVisibility.read(FORM, values, engine);
    return GroupRows.read(MEMBERS, values.get("g"), view.rowsOf(MEMBERS));
  }

  @Test
  void eachRowShowsItsOwnSubfieldsAndAsksOnlyForTheShownOnes() {
    GroupRows rows = read(Map.of("f1", "Y", "g", List.of(
        Map.of("s1", "PJ", "s2", "1"), Map.of("s1", "PF"))));

    assertTrue(rows.ok(), rows.missing().toString());
    assertEquals(List.of(Map.of("papel", "PJ", "cnpj", "1"),
        Map.of("papel", "PF")), rows.rows());
  }

  @Test
  void aShownRequiredSubfieldIsMissingAtTheAddressOfItsRow() {
    GroupRows rows = read(Map.of("g",
        List.of(Map.of("s1", "PF"), Map.of("s1", "PJ"))));

    assertEquals(List.of("g/2/s2"), rows.missingAt());
    assertEquals(List.of("Sócios, linha 2: CNPJ"), rows.missing());
  }

  @Test
  void aRowRuleReadsTheFieldBeforeTheGroup() {
    GroupRows rows = read(Map.of("f1", "X", "g",
        List.of(Map.of("s1", "PF", "s3", "ok"))));

    assertEquals(List.of(Map.of("papel", "PF", "nota", "ok")), rows.rows());
  }

  @Test
  void aHiddenSubfieldIsNotReadByTheNextRule() {
    GroupRows rows = read(Map.of("g",
        List.of(Map.of("s1", "PF", "s2", "9", "s4", "Sul"))));

    assertEquals(List.of(Map.of("papel", "PF")), rows.rows());
  }

  @Test
  void theHiddenCellsLeaveTheRequestBeforeItIsWritten() {
    Map<String, Object> values = Map.of("f1", "Y", "g", List.of(
        Map.of("s1", "PF", "s2", "9", "s3", "x", "s4", "Sul"),
        Map.of("s1", "PJ", "s2", "1", "s3", "x", "s4", "Sul")));

    Map<String, Object> kept = GroupCells.withoutHidden(FORM, values, engine);

    assertEquals(List.of(Map.of("s1", "PF"),
        Map.of("s1", "PJ", "s2", "1", "s4", "Sul")), kept.get("g"));
    assertEquals("Y", kept.get("f1"));
  }

  @Test
  void aValueThatIsNotRowsIsKeptToBeRefused() {
    Map<String, Object> kept = GroupCells.withoutHidden(FORM,
        Map.of("g", "texto"), engine);

    assertEquals("texto", kept.get("g"));
  }

  @Test
  void aListItemOfARowHasTheLimitOfTheRowText() {
    StepField group = StepField.of("g", "Sócios", StepField.GROUP)
        .withFields(List.of(StepField.of("s1", "Telefones", StepField.LIST)
            .withItemType(StepField.TEXT)));

    GroupRows fits = GroupRows.read(group, List.of(Map.of("s1",
        List.of("a".repeat(StepField.MAX_ROW_TEXT)))));
    GroupRows tooLong = GroupRows.read(group, List.of(Map.of("s1",
        List.of("a".repeat(StepField.MAX_ROW_TEXT + 1)))));

    assertTrue(fits.ok(), fits.invalid().toString());
    assertEquals(List.of("g/1/s1"), tooLong.invalidAt());
  }

  @Test
  void theOptionCitedInARowRuleIsExtractedWithItsPath() {
    Checked checked = assertInstanceOf(Checked.class,
        engine.checkFormRule("linha.papel == \"PJ\""));

    assertEquals(
        List.of(new Comparison("linha.papel", Operator.EQUALS, List.of("PJ"))),
        checked.comparisons());
  }
}
