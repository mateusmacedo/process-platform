package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.RepeatedSteps;
import dev.processplatform.process.graph.domain.model.StepField;

/**
 * A entrada do modelo, em valores comuns: a intenção, o texto e as respostas
 * da pessoa, a seleção e o recorte do desenho. O que está vazio fica de fora.
 */
final class ModelInput {

  private ModelInput() {
  }

  static Map<String, Object> of(SuggestionIntent intent,
      SuggestionSelection selection, SuggestionMaterial material) {
    Map<String, Object> input = new LinkedHashMap<>();
    input.put(ContractFields.INTENT, intent.value());
    input.put(ContractFields.TEXT, material.text());
    input.put(ContractFields.ANSWERS, answersOf(material));
    if (intent == SuggestionIntent.FILL_FIELD) {
      putFill(input, material);
      return input;
    }
    input.put(ContractFields.SELECTION, selectionOf(selection));
    input.put(ContractFields.DESIGN, designOf(material.design(),
        intent == SuggestionIntent.EDIT_FIELD));
    if (intent.allows(OperationType.SET_ACTIVITY)) {
      input.put(ContractFields.ACTIVITIES, material.activities().stream()
          .<Object>map(CatalogActivity::toValues).toList());
    }
    return input;
  }

  /**
   * A entrada de uma volta com ferramentas: do desenho vão só o identificador,
   * o tipo, o nome e as ligações, e o resto sai pelas leituras.
   */
  static Map<String, Object> sketch(SuggestionIntent intent,
      SuggestionSelection selection, SuggestionMaterial material) {
    Map<String, Object> input = of(intent, selection, material);
    if (intent == SuggestionIntent.FILL_FIELD) {
      return input;
    }
    List<Object> steps = new ArrayList<>();
    for (Node node : material.design().nodes()) {
      Map<String, Object> step = new LinkedHashMap<>();
      step.put(ContractFields.NODE_ID, node.id());
      step.put(ContractFields.KIND, node.kind().value());
      putText(step, ContractFields.LABEL, node.label());
      steps.add(step);
    }
    List<Object> links = material.design().edges().stream()
        .<Object>map(ModelInput::linkOf).toList();
    input.put(ContractFields.DESIGN, Map.of(ContractFields.STEPS, steps,
        ContractFields.LINKS, links));
    return input;
  }

  private static void putFill(Map<String, Object> input,
      SuggestionMaterial material) {
    material.target().ifPresent(target -> input.put(ContractFields.FIELD,
        Map.of(ContractFields.FIELD_ID, target.fieldId())));
    input.put(ContractFields.SOURCES,
        material.sources().stream().map(ModelInput::sourceOf).toList());
  }

  private static Object sourceOf(FillSource source) {
    Map<String, Object> shown = new LinkedHashMap<>();
    shown.put(ContractFields.SOURCE_ID, source.sourceId());
    shown.put(ContractFields.KIND,
        source.kind().name().toLowerCase(Locale.ROOT));
    shown.put(ContractFields.LABEL, source.label());
    shown.put(ContractFields.TEXT, source.text());
    return shown;
  }

  /** Quantos caracteres a entrada tem, contando os nomes dos campos. */
  static int lengthOf(Object value) {
    int length = 0;
    if (value instanceof Map<?, ?> map) {
      for (Map.Entry<?, ?> entry : map.entrySet()) {
        length += lengthOf(entry.getKey()) + lengthOf(entry.getValue());
      }
      return length;
    }
    if (value instanceof List<?> list) {
      for (Object item : list) {
        length += lengthOf(item);
      }
      return length;
    }
    return String.valueOf(value).length();
  }

  private static List<Object> answersOf(SuggestionMaterial material) {
    List<Object> answers = new ArrayList<>();
    for (GivenAnswer given : material.answers()) {
      Map<String, Object> answer = new LinkedHashMap<>();
      answer.put(ContractFields.QUESTION, given.question());
      answer.put(ContractFields.ANSWER, given.answer());
      answers.add(answer);
    }
    return answers;
  }

  private static Map<String, Object> selectionOf(
      SuggestionSelection selection) {
    Map<String, Object> selected = new LinkedHashMap<>();
    putText(selected, ContractFields.NODE_ID, selection.nodeId());
    putText(selected, ContractFields.BRANCH_ID, selection.branchId());
    putText(selected, ContractFields.FIELD_ID, selection.fieldId());
    return selected;
  }

  private static Map<String, Object> designOf(Graph design,
      boolean withRules) {
    List<Object> steps = new ArrayList<>();
    for (Node node : design.nodes()) {
      steps.add(stepOf(design, node, withRules));
    }
    List<Object> links = new ArrayList<>();
    for (Edge edge : design.edges()) {
      links.add(linkOf(edge));
    }
    Map<String, Object> written = new LinkedHashMap<>();
    written.put(ContractFields.STEPS, steps);
    written.put(ContractFields.LINKS, links);
    return written;
  }

  /**
   * O bloco em valores comuns, sem o responsável.
   *
   * @param withRules
   *          se a regra que cada campo já tem vai junto
   */
  static Map<String, Object> stepOf(Graph design, Node node,
      boolean withRules) {
    Map<String, Object> step = new LinkedHashMap<>();
    step.put(ContractFields.NODE_ID, node.id());
    step.put(ContractFields.KIND, node.kind().value());
    putText(step, ContractFields.LABEL, node.label());
    putText(step, ContractFields.KEY, node.data().text(NodeField.KEY));
    putText(step, ContractFields.INSTRUCTIONS,
        node.data().text(NodeField.INSTRUCTIONS));
    putList(step, ContractFields.BRANCHES, branchesOf(node));
    putText(step, ContractFields.DEFAULT_BRANCH_ID,
        node.data().text(NodeField.DEFAULT_BRANCH_ID));
    putList(step, ContractFields.FIELDS, fieldsOf(node, withRules));
    putText(step, ContractFields.OUTCOME,
        node.data().text(NodeField.OUTCOME));
    putText(step, ContractFields.OUTCOME_LABEL,
        node.data().text(NodeField.OUTCOME_LABEL));
    putText(step, ContractFields.ACTIVITY,
        node.data().text(NodeField.ACTIVITY_TYPE));
    putList(step, ContractFields.FILLED_INPUTS, node.data().inputMappings()
        .stream().<Object>map(DataMapping::key).toList());
    if (RepeatedSteps.isRepeated(node)) {
      step.put(ContractFields.REPEATS, true);
    }
    putList(step, ContractFields.OTHER_DATA,
        OfferedData.beyondTheForm(design, node.id()));
    return step;
  }

  private static List<Object> branchesOf(Node node) {
    List<Object> branches = new ArrayList<>();
    for (Branch branch : node.data().branches()) {
      Map<String, Object> written = new LinkedHashMap<>();
      written.put(ContractFields.BRANCH_ID, branch.id());
      putText(written, ContractFields.LABEL, branch.label());
      putText(written, ContractFields.CONDITION, branch.condition());
      putText(written, ContractFields.DESCRIPTION, branch.description());
      branches.add(written);
    }
    return branches;
  }

  private static List<Object> fieldsOf(Node node, boolean withRules) {
    List<Object> fields = new ArrayList<>();
    for (StepField field : node.data().fields()) {
      Map<String, Object> written = new LinkedHashMap<>();
      written.put(ContractFields.FIELD_ID, field.id());
      putText(written, ContractFields.LABEL, field.label());
      written.put(ContractFields.FIELD_TYPE, field.type());
      putText(written, ContractFields.DATA_KEY, field.key());
      written.put(ContractFields.REQUIRED, field.required());
      if (field.options() != null) {
        putList(written, ContractFields.OPTIONS, field.options());
      }
      if (withRules) {
        putText(written, ContractFields.VISIBLE_WHEN, field.visibleWhen());
      }
      fields.add(written);
    }
    return fields;
  }

  private static Map<String, Object> linkOf(Edge edge) {
    Map<String, Object> link = new LinkedHashMap<>();
    link.put(ContractFields.EDGE_ID, edge.id());
    link.put(ContractFields.NODE_ID, edge.source());
    if (!Ports.SINGLE_OUTPUT.equals(edge.outputPort())) {
      link.put(ContractFields.PORT, edge.outputPort());
    }
    link.put(ContractFields.TARGET_ID, edge.target());
    return link;
  }

  private static void putText(Map<String, Object> into, String name,
      String text) {
    if (text != null && !text.isBlank()) {
      into.put(name, text);
    }
  }

  private static void putList(Map<String, Object> into, String name,
      List<?> items) {
    if (!items.isEmpty()) {
      into.put(name, items);
    }
  }
}
