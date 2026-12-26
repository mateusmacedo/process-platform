package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.node;

import java.util.List;

/** O bloco de script dos testes, com os resultados declarados. */
public final class ScriptGraphs {

  /** O script do bloco, que cada teste combina com um resultado. */
  public static final String SCRIPT = "{\"total\": 1}";

  private ScriptGraphs() {
  }

  /** O bloco com o {@link #SCRIPT} e estes resultados. */
  public static Node script(String id, StepField... results) {
    return script(id, SCRIPT, results);
  }

  public static Node script(String id, String written,
      StepField... results) {
    return unwritten(id, results).with(NodeField.SCRIPT, written);
  }

  /** O bloco que ainda não tem script. */
  public static Node unwritten(String id, StepField... results) {
    return node(id, NodeKind.SCRIPT_TASK)
        .with(NodeField.SCRIPT_FORMAT, ScriptBlocks.CEL_FORMAT)
        .with(NodeField.FIELDS, List.of(results));
  }

  /** Um resultado, com o nome também como id. */
  public static StepField result(String name, ActivityField.Type type) {
    return new StepField(name, name, type.stepFieldType(), false, null, name,
        null, null);
  }
}
