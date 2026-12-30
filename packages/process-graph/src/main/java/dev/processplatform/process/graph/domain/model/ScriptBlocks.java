package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * O bloco de script (BPMN 2.0.2, 10.2.3.1): uma expressão CEL que devolve um
 * mapa com os resultados declarados nos campos do bloco.
 */
public final class ScriptBlocks {

  private static final Set<String> RESULT_TYPES = Set.of(StepField.TEXT,
      "number", "date", StepField.CHOICE, "checkbox");

  /** O único formato que a plataforma executa. */
  public static final String CEL_FORMAT = "text/x-cel";

  private ScriptBlocks() {
  }

  public static boolean isScript(Node node) {
    return node.kind() == NodeKind.SCRIPT_TASK;
  }

  /** O script escrito, ou {@code null} sem um. */
  public static String scriptOf(Node node) {
    return RunStep.filled(node.data().text(NodeField.SCRIPT));
  }

  /**
   * Se um resultado pode ser do tipo, um dos mesmos da saída de uma atividade
   * ({@link ActivityField.Type}).
   */
  public static boolean returns(String type) {
    return RESULT_TYPES.contains(type);
  }

  /** O script está no formato que a plataforma executa. */
  public static boolean runsHere(Node node) {
    return CEL_FORMAT
        .equals(RunStep.filled(node.data().text(NodeField.SCRIPT_FORMAT)));
  }

  /**
   * Os resultados como os campos que uma pessoa preenche quando conclui a
   * etapa no lugar do script: todos são obrigatórios, porque o script também
   * precisa devolver todos.
   *
   * <p>
   * NOTE: a caixa obrigatória só aceita marcada, e o resultado pode ser falso.
   */
  static List<StepField> resultFields(List<StepField> declared) {
    List<StepField> results = new ArrayList<>();
    for (StepField field : declared) {
      if (returns(field.type())) {
        boolean required = !ActivityField.Type.BOOLEAN.stepFieldType()
            .equals(field.type());
        results.add(new StepField(field.id(), field.label(), field.type(),
            required, field.options(), field.key(), null, null));
      }
    }
    return results;
  }
}
