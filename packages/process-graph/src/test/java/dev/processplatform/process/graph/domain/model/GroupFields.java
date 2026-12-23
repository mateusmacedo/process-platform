package dev.processplatform.process.graph.domain.model;

import java.util.List;

/** O grupo de sócios que os testes do campo que se repete usam. */
final class GroupFields {

  private GroupFields() {
  }

  static StepField partners() {
    return group(List.of(
        new StepField("s1", "Nome", "text", true, null, "nome", null),
        new StepField("s2", "Parte", "number", false, null, "parte", null),
        new StepField("s3", "Desde", "date", false, null, "desde", null),
        new StepField("s4", "Papel", StepField.CHOICE, false,
            List.of("A", "B"), "papel", null),
        new StepField("s5", "Assina", "checkbox", false, null, "assina",
            null)));
  }

  static StepField group(List<StepField> fields) {
    return new StepField("g", "Sócios", StepField.GROUP, false, null,
        "socios", null, null, null, fields);
  }
}
