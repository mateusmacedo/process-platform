package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class StepFieldTest {

  private static final StepField FIELD = StepField.of("a", "Nome", "text");

  @Test
  void aBlankRuleIsTheSameAsNoRule() {
    StepField blank = FIELD.withVisibleWhen(" \n ");

    assertNull(blank.visibleWhen());
    assertFalse(blank.hasVisibilityRule());
    assertEquals(FIELD, blank);
  }

  @Test
  void theFieldBuiltWithoutARuleHasNone() {
    StepField list = new StepField("l", "Itens", StepField.LIST, false, null,
        "itens", null, "text");

    assertFalse(list.hasVisibilityRule());
  }

  @Test
  void keepsTheRuleWhenAnotherPropertyChanges() {
    StepField ruled = FIELD.withVisibleWhen("formulario.tipo == \"PJ\"");

    StepField changed = ruled.withKey("nome").withInitial("1")
        .withOptions(List.of("A")).withItemType("text");

    assertTrue(changed.hasVisibilityRule());
    assertEquals(ruled.visibleWhen(), changed.visibleWhen());
  }

  @Test
  void onlyTheGroupKeepsItsSubfields() {
    StepField subfield = StepField.of("s1", "Nome", "text");
    StepField group = StepField.of("g", "Sócios", StepField.GROUP)
        .withFields(List.of(subfield));

    assertTrue(group.isGroup());
    assertEquals(List.of(subfield), group.subfields());
    assertEquals(List.of(subfield),
        group.withKey("socios").withInitial("x").withVisibleWhen("true")
            .withOptions(null).withItemType(null).fields());
    assertNull(StepField.of("t", "T", "text")
        .withFields(List.of(subfield)).fields());
    assertEquals(List.of(), StepField.of("t", "T", "text").subfields());
  }
}
