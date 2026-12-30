package dev.processplatform.inference.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.processplatform.inference.domain.model.OutputShape.Choice;
import dev.processplatform.inference.domain.model.OutputShape.Flag;
import dev.processplatform.inference.domain.model.OutputShape.ListOf;
import dev.processplatform.inference.domain.model.OutputShape.ObjectOf;
import dev.processplatform.inference.domain.model.OutputShape.Text;

class OutputShapeTest {

  private static final ObjectOf STEP = new ObjectOf("Um bloco", Map.of(
      "label", new Text("O nome"),
      "kind", new Choice("O tipo", List.of("", "decision")),
      "required", new Flag("Se é obrigatório"),
      "options", new ListOf("As opções", new Text("Uma opção"))));

  private static Map<String, Object> step(Object label, Object kind,
      Object required, Object options) {
    return Map.of("label", label, "kind", kind, "required", required,
        "options", options);
  }

  @Test
  void aValueWithEveryFieldFits() {
    assertEquals(Optional.empty(), STEP.mismatch("",
        step("Pedido", "decision", true, List.of("Sim", "Não"))));
  }

  @Test
  void theBlankOfAShapeFitsTheShape() {
    assertEquals(step("", "", false, List.of()), STEP.blank());
    assertEquals(Optional.empty(), STEP.mismatch("", STEP.blank()));
  }

  @Test
  void theBlankOfAChoiceWithoutTheEmptyOptionIsTheFirstOne() {
    assertEquals("a", new Choice("", List.of("a", "b")).blank());
  }

  @Test
  void theMismatchTellsWhereTheValueIs() {
    assertEquals(Optional.of("label"),
        STEP.mismatch("", step(1, "decision", true, List.of())));
    assertEquals(Optional.of("steps[0].kind"), new ObjectOf("", Map.of(
        "steps", new ListOf("Os blocos", STEP))).mismatch("", Map.of(
            "steps", List.of(step("a", "script", true, List.of())))));
    assertEquals(Optional.of("required"),
        STEP.mismatch("", step("a", "", "sim", List.of())));
    assertEquals(Optional.of("options[1]"),
        STEP.mismatch("", step("a", "", true, List.of("Sim", 2))));
    assertEquals(Optional.of("options"),
        STEP.mismatch("", step("a", "", true, "Sim")));
  }

  @Test
  void aMissingFieldAndAnUnknownOneAreMismatches() {
    ObjectOf shape = new ObjectOf("", Map.of("text", new Text("")));

    assertEquals(Optional.of("text"), shape.mismatch("", Map.of()));
    assertEquals(Optional.of("other"),
        shape.mismatch("", Map.of("text", "a", "other", "b")));
    assertEquals(Optional.of(""), shape.mismatch("", "texto"));
  }

  @ParameterizedTest
  @CsvSource({"decision,true", "script,false"})
  void aChoiceTakesOnlyItsOptions(String value, boolean fits) {
    Choice kind = new Choice("O tipo", List.of("decision"));

    assertEquals(fits, kind.mismatch("kind", value).isEmpty());
  }

  @Test
  void aChoiceWithoutOptionsAndAnObjectWithoutFieldsAreRefused() {
    List<String> noOptions = List.of();
    Map<String, OutputShape> noFields = Map.of();

    assertThrows(IllegalArgumentException.class,
        () -> new Choice("", noOptions));
    assertThrows(IllegalArgumentException.class,
        () -> new ObjectOf("", noFields));
  }
}
