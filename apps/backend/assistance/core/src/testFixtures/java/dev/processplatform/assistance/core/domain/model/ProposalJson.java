package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Monta a resposta do modelo como ela chega ao núcleo, em valores comuns: o
 * teste diz só os campos que interessam, e os outros vêm vazios.
 */
public final class ProposalJson {

  private final List<Object> operations = new ArrayList<>();
  private final List<Object> questions = new ArrayList<>();
  private final List<Object> examples = new ArrayList<>();
  private final List<Object> references = new ArrayList<>();
  private final List<Object> limitations = new ArrayList<>();
  private Map<String, Object> fieldSuggestion = object("fieldId", "",
      "value", "");

  /** Nomes e valores em pares, na ordem escrita. */
  public static Map<String, Object> object(Object... pairs) {
    Map<String, Object> object = new LinkedHashMap<>();
    for (int i = 0; i < pairs.length; i += 2) {
      object.put((String) pairs[i], pairs[i + 1]);
    }
    return object;
  }

  public ProposalJson operation(String type, Object... changed) {
    Map<String, Object> operation = object("type", type, "id", "", "nodeId",
        "", "port", "", "targetId", "", "edgeId", "", "branchId", "",
        "fieldId", "", "kind", "", "label", "", "source", "", "fieldType",
        "", "key", "", "required", false, "options", List.of(), "dataNodeId",
        "", "dataKey", "", "operator", "", "value", "", "assignee", "");
    operation.putAll(object(changed));
    operations.add(operation);
    return this;
  }

  public ProposalJson question(String question, String nodeId) {
    questions.add(object("question", question, "options",
        List.of("Sim", "Não"), "nodeId", nodeId));
    return this;
  }

  public ProposalJson example(String nodeId, String dataKey, String value,
      String branchId, boolean visible) {
    Map<String, Object> given = object("nodeId", nodeId, "dataKey", dataKey,
        "value", value);
    examples.add(object("values", List.of(given), "expectedBranchId",
        branchId, "expectedVisible", visible));
    return this;
  }

  public ProposalJson exampleWithoutValues() {
    examples.add(object("values", List.of(), "expectedBranchId", "",
        "expectedVisible", false));
    return this;
  }

  public ProposalJson reference(String kind, String nodeId, String itemId) {
    references.add(object("kind", kind, "nodeId", nodeId, "itemId", itemId));
    return this;
  }

  public ProposalJson limitation(String limitation) {
    limitations.add(limitation);
    return this;
  }

  public ProposalJson fieldSuggestion(String fieldId, String value) {
    fieldSuggestion = object("fieldId", fieldId, "value", value);
    return this;
  }

  public Map<String, Object> explained(String text) {
    Map<String, Object> explanation = object("text", text, "references",
        references, "limitations", limitations, "fieldSuggestion",
        fieldSuggestion);
    return object("operations", operations, "openQuestions", questions,
        "examples", examples, "explanation", explanation);
  }

  public Map<String, Object> build() {
    return explained("A compra acima do limite vai à diretoria.");
  }
}
