package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static dev.processplatform.process.graph.domain.model.RunGraphs.plan;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class FieldCheckTest {

  private static FieldCheck pathed(String path) {
    return new FieldCheck("c-1", path, "Recusado", null);
  }

  private static FieldCheck worded(String message) {
    return new FieldCheck("c-1", "/{valor}", message, null);
  }

  @Test
  void acceptsThePlaceOfTheValueAsSegmentOrParameter() {
    for (String path : List.of("/{valor}", "/a/{valor}/b", "/a/{valor}?x=1",
        "/?q={valor}", "/a?x=1&q={valor}")) {
      assertTrue(pathed(path).hasValidPath(), path);
    }
  }

  @Test
  void refusesAPathThatLeavesTheConnectionOrLosesTheValue() {
    for (String path : List.of("a/{valor}", "//host/{valor}", "/a/{valor}/",
        "/a/../{valor}", "/a%2F/{valor}", "/{valor}#x", "/a b/{valor}",
        "/a", "/{valor}/{valor}", "/{x}/{valor}", "/x-{valor}",
        "/a?{valor}=1", "/a?={valor}", "/a?q=x{valor}", "/a?b?q={valor}",
        "/" + "a".repeat(FieldCheck.MAX_PATH) + "/{valor}")) {
      assertFalse(pathed(path).hasValidPath(), path);
    }
    assertFalse(pathed(null).hasValidPath());
  }

  @Test
  void asksForAMessageUpToTheLimit() {
    assertTrue(worded("m".repeat(FieldCheck.MAX_MESSAGE)).hasValidMessage());
    assertFalse(
        worded("m".repeat(FieldCheck.MAX_MESSAGE + 1)).hasValidMessage());
    assertFalse(worded(" ").hasValidMessage());
    assertFalse(worded(null).hasValidMessage());
  }

  @Test
  void allowsByDefaultWhenTheApiDoesNotAnswer() {
    FieldCheck silent = new FieldCheck(null, "/{valor}", "Recusado", " ");
    FieldCheck blocking = new FieldCheck("c-1", "/{valor}", "Recusado",
        FieldCheck.BLOCK);
    FieldCheck unknown = new FieldCheck("c-1", "/{valor}", "Recusado", "x");

    assertEquals(FieldCheck.ALLOW, silent.whenUnavailable());
    assertFalse(silent.hasConnection());
    assertFalse(silent.blocksWhenUnavailable());
    assertTrue(blocking.blocksWhenUnavailable());
    assertTrue(blocking.hasKnownWhenUnavailable());
    assertTrue(blocking.hasConnection());
    assertFalse(unknown.hasKnownWhenUnavailable());
  }

  @Test
  void theCompiledStepKeepsTheCheckOfTheField() {
    FieldCheck check = pathed("/{valor}");
    StepField field = new StepField("f", "CNPJ", StepField.TEXT, true, null,
        "cnpj", null).withCheck(check);
    Node step = node("t", NodeKind.TASK).with(NodeField.FIELDS,
        List.of(field));

    RunLevel level = plan(graph(
        List.of(node("s", NodeKind.START), step, end("e")),
        List.of(link("s", "t"), link("t", "e"))));
    StepField compiled = level.step("t").orElseThrow().formFields().get(0);

    assertEquals(check, compiled.check());
    assertTrue(compiled.hasCheck());
    assertNull(StepField.of("g", "G", StepField.TEXT).check());
  }
}
