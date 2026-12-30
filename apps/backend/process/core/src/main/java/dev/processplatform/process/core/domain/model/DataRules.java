package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.ActivityInForce;
import dev.processplatform.process.graph.domain.model.ActivityType;
import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.DataKeys;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventDefinitions;
import dev.processplatform.process.graph.domain.model.EventInput;
import dev.processplatform.process.graph.domain.model.EventOutput;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.GraphPaths;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.MessageTasks;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.OfferedStep;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.port.out.ActivityTypes;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Os dados que passam de um nó a outro: chaves que não servem ou se repetem e
 * expressões com erro de escrita ou que leem um dado que não existe
 * ({@code validation-data.ts}), inclusive as da entrada da atividade
 * (ADR 0044).
 *
 * <p>
 * NOTE: o resultado de cada etapa é o da semântica que a publicação grava:
 * no bloco que executa a atividade, a saída dela, e não os campos a
 * preencher desenhados, que ficam sem conferência.
 */
final class DataRules {

  private static final String KEY_FORMAT_TEXT = "use letras minúsculas, "
      + "números e \"_\", começando por letra";
  private static final String BAD_KEY_FORMAT = " não serve; "
      + KEY_FORMAT_TEXT;

  private static final String REPEATED_KEY = "data-key-repeated";
  private static final String USED_TWICE = " é usada por mais de um bloco";

  /** {@code etapas}, o bloco e o dado. */
  private static final int SOURCE_PARTS = 3;

  private final ExpressionEngine expressions;
  private final ActivityTypes activities;
  private final FieldVisibilityRules visibility;
  private final PresentationRules presentation;
  private final CandidateExpressionRules candidates;
  private final ScriptRules scripts;
  private final RepetitionDataRules repetition;
  private final BoundaryTimeRules boundaryTimes;

  /** Sem catálogo de atividades. */
  DataRules(ExpressionEngine expressions) {
    this(expressions, ActivityTypes.none());
  }

  DataRules(ExpressionEngine expressions, ActivityTypes activities) {
    this.expressions = Objects.requireNonNull(expressions, "expressions");
    this.activities = Objects.requireNonNull(activities, "activities");
    this.visibility = new FieldVisibilityRules(expressions);
    this.presentation = new PresentationRules(expressions);
    this.candidates = new CandidateExpressionRules(expressions);
    this.scripts = new ScriptRules(expressions);
    this.repetition = new RepetitionDataRules(expressions);
    this.boundaryTimes = new BoundaryTimeRules(expressions);
  }

  /** {@code owner} é o subprocesso dono do canvas, ou {@code null}. */
  List<ValidationIssue> of(Graph graph, Node owner) {
    List<OfferedStep> steps = offeredSteps(graph);
    Set<String> inputs = owner == null ? null : declaredInputs(owner);
    Set<String> repeated = repeatedKeys(graph);
    ChoiceOptions choices = choicesOf(graph);
    List<ValidationIssue> issues = new ArrayList<>();
    for (Node node : graph.nodes()) {
      issues.addAll(blockKeyIssues(node, repeated));
      issues.addAll(capturedKeyIssues(node, repeated));
      issues.addAll(receivedKeyIssues(node, repeated));
      issues.addAll(payloadIssues(graph, node, steps, inputs, choices));
      issues.addAll(boundaryTimes.of(graph, node, steps, inputs, choices));
      if (!node.type().hasDataKey()) {
        continue;
      }
      Set<String> upstream = GraphPaths.upstream(graph, node.id());
      DataContext context = new DataContext(steps, inputs, upstream)
          .withChoices(choices);
      issues.addAll(drawnFieldIssues(node, context));
      issues.addAll(activityInputIssues(graph, node, context));
      issues.addAll(sentMessageIssues(node, context));
      issues.addAll(ruleIssues(node, context));
      issues.addAll(subprocessIssues(graph, node, context));
      issues.addAll(sourceIssues(graph, node, context));
      issues.addAll(presentation.of(node, context.forFieldsOf(node)));
      issues.addAll(candidates.of(node, context));
      issues.addAll(scripts.of(node, context));
      issues.addAll(repetition.of(node, context));
    }
    return issues;
  }

  /**
   * A fonte do "para cada" é {@code etapas.<bloco>.<dado>}, com um campo de
   * lista de um bloco por onde o fluxo passa antes dele (ADR 0041).
   */
  private List<ValidationIssue> sourceIssues(Graph graph, Node node,
      DataContext context) {
    if (node.kind() != NodeKind.FOR_EACH) {
      return List.of();
    }
    String source = node.data().text(NodeField.SOURCE);
    if (Names.isBlank(source)) {
      return List.of(sourceIssue("missing-for-each-source", node,
          "não indica a lista de origem dos itens"));
    }
    if (isListBefore(graph, Names.trim(source), context)) {
      return List.of();
    }
    return List.of(sourceIssue("for-each-source-not-list", node,
        "a lista de origem precisa ser um campo de lista de uma etapa"
            + " anterior, como etapas.<bloco>.<campo>"));
  }

  private boolean isListBefore(Graph graph, String source,
      DataContext context) {
    String[] parts = source.split("\\.", -1);
    boolean shaped = parts.length == SOURCE_PARTS
        && ExpressionEngine.STEPS_ROOT.equals(parts[0]);
    Optional<OfferedStep> step = shaped
        ? context.step(parts[1])
        : Optional.empty();
    if (step.isEmpty() || !context.upstream().contains(step.get().nodeId())) {
      return false;
    }
    return graph.node(step.get().nodeId())
        .map(owner -> OfferedStep.listKeys(owner, Semantics.CURRENT,
            graph.declarations(), activities).contains(parts[2]))
        .orElse(false);
  }

  private static ValidationIssue sourceIssue(String code, Node node,
      String text) {
    return ValidationIssue.ofNode(code, node.id(),
        node.name() + ": " + text + ".").about(NodeField.SOURCE);
  }

  /** Entradas que o subprocesso declara com chave válida. */
  static Set<String> declaredInputs(Node node) {
    Set<String> keys = new LinkedHashSet<>();
    for (DataMapping mapping : node.data().dataInputs()) {
      String key = Names.trim(mapping.key());
      if (DataKeys.isDataKey(key)) {
        keys.add(key);
      }
    }
    return keys;
  }

  /**
   * As chaves escritas nos blocos, nas saídas dos eventos de captura e nas
   * tarefas de recebimento.
   */
  private static Set<String> repeatedKeys(Graph graph) {
    Set<String> seen = new HashSet<>();
    Set<String> repeated = new HashSet<>();
    for (Node node : graph.nodes()) {
      for (String key : writtenKeys(node)) {
        if (!seen.add(key)) {
          repeated.add(key);
        }
      }
    }
    return repeated;
  }

  private static List<String> writtenKeys(Node node) {
    List<String> keys = new ArrayList<>();
    String written = writtenKey(node);
    if (node.type().hasDataKey() && DataKeys.isDataKey(written)) {
      keys.add(written);
    }
    MessageTasks.outputKeyOf(node).ifPresent(keys::add);
    for (EventOutput output : node.data().eventOutputs()) {
      String key = Names.trim(output.key());
      if (DataKeys.isDataKey(key)) {
        keys.add(key);
      }
    }
    return keys;
  }

  private static List<ValidationIssue> capturedKeyIssues(Node node,
      Set<String> repeated) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (EventOutput output : node.data().eventOutputs()) {
      String key = Names.trim(output.key());
      if (repeated.contains(key)) {
        issues.add(itemIssue(REPEATED_KEY, node, output.definitionId(),
            keyText(key) + USED_TWICE)
            .about(NodeField.EVENT_OUTPUTS));
      }
    }
    return issues;
  }

  /** A chave em que a tarefa de recebimento guarda os dados da mensagem. */
  private static List<ValidationIssue> receivedKeyIssues(Node node,
      Set<String> repeated) {
    String written = node.data().text(NodeField.OUTPUT_KEY);
    if (node.kind() != NodeKind.RECEIVE_TASK || Names.isBlank(written)) {
      return List.of();
    }
    String key = Names.trim(written);
    if (!DataKeys.isDataKey(key)) {
      return List.of(nodeIssue("data-key-format", node,
          keyText(key) + BAD_KEY_FORMAT).about(NodeField.OUTPUT_KEY));
    }
    if (repeated.contains(key)) {
      return List.of(nodeIssue(REPEATED_KEY, node,
          keyText(key) + USED_TWICE)
          .about(NodeField.OUTPUT_KEY));
    }
    return List.of();
  }

  /** A expressão de cada campo da mensagem que a plataforma publica. */
  private List<ValidationIssue> sentMessageIssues(Node node,
      DataContext context) {
    return MessageTasks.sentByPlatform(node)
        ? mappedIssues(node, node.data().inputMappings(), "da mensagem",
            NodeField.INPUT_MAPPINGS, context)
        : List.of();
  }

  /** A expressão de cada campo da carga que o evento de lançamento leva. */
  private List<ValidationIssue> payloadIssues(Graph graph, Node node,
      List<OfferedStep> steps, Set<String> inputs, ChoiceOptions choices) {
    if (node.data().eventInputs().isEmpty()) {
      return List.of();
    }
    DataContext context = new DataContext(steps, inputs,
        GraphPaths.upstream(graph, node.id())).withChoices(choices);
    List<ValidationIssue> issues = new ArrayList<>();
    Map<String, String> nouns = payloadNouns(graph.declarations(), node);
    for (EventInput input : node.data().eventInputs()) {
      String owner = nouns.getOrDefault(input.definitionId(), "do evento");
      issues.addAll(mappedIssues(node, input.mappings(), owner,
          NodeField.EVENT_INPUTS, context));
    }
    return issues;
  }

  /** {@code owner} diz de quem é a carga, como em "da mensagem". */
  private List<ValidationIssue> mappedIssues(Node node,
      List<DataMapping> mappings, String owner, NodeField field,
      DataContext context) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (DataMapping mapping : mappings) {
      String where = "o campo \"" + mapping.key() + "\" " + owner;
      String expression = Names.trim(mapping.expression());
      if (expression.isEmpty()) {
        issues.add(itemIssue("payload-blank", node, mapping.id(),
            where + " precisa de uma expressão").about(field));
        continue;
      }
      checked(node, "payload-expression", mapping.id(), where, expression,
          context).map(issue -> issue.about(field)).ifPresent(issues::add);
    }
    return issues;
  }

  /** De quem é a carga de cada definição do nó, como a mensagem diz. */
  private static Map<String, String> payloadNouns(Declarations declarations,
      Node node) {
    Map<String, String> nouns = new HashMap<>();
    for (EventDefinition definition : EventDefinitions.of(node,
        declarations)) {
      nouns.put(definition.id(), EventRules.ofNoun(definition));
    }
    return nouns;
  }

  private static List<ValidationIssue> blockKeyIssues(Node node,
      Set<String> repeated) {
    String key = writtenKey(node);
    if (!node.type().hasDataKey() || key == null || key.isEmpty()) {
      return List.of();
    }
    if (!DataKeys.isDataKey(key)) {
      return List.of(nodeIssue("data-key-format", node,
          keyText(key) + BAD_KEY_FORMAT));
    }
    if (repeated.contains(key)) {
      return List.of(nodeIssue(REPEATED_KEY, node,
          keyText(key) + USED_TWICE));
    }
    return List.of();
  }

  private ChoiceOptions choicesOf(Graph graph) {
    return ChoiceOptions.ofSteps(expressions, graph, activities);
  }

  private List<OfferedStep> offeredSteps(Graph graph) {
    return OfferedStep.of(graph, Semantics.CURRENT, activities);
  }

  /**
   * As chaves, os valores iniciais e as regras de exibição dos campos a
   * preencher desenhados; o bloco que executa a atividade não os usa, e o
   * editor não os mostra.
   */
  private List<ValidationIssue> drawnFieldIssues(Node node,
      DataContext context) {
    if (ActivityIssues.worksByItself(node)) {
      return List.of();
    }
    List<ValidationIssue> issues = new ArrayList<>(fieldKeyIssues(node));
    issues.addAll(initialIssues(node, context.forFieldsOf(node)));
    issues.addAll(visibility.of(node));
    return issues;
  }

  /**
   * A expressão de cada campo da entrada da atividade, com o que a etapa
   * enxerga. O campo que a atividade não tem e a segunda expressão do mesmo
   * campo já são problemas do bloco ({@code ActivityRules}) e ficam de fora.
   */
  private List<ValidationIssue> activityInputIssues(Graph graph, Node node,
      DataContext context) {
    Optional<ActivityType> activity = ActivityIssues.runsActivity(node)
        ? ActivityInForce.of(node, graph.declarations(), activities)
        : Optional.empty();
    if (activity.isEmpty()) {
      return List.of();
    }
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (DataMapping mapping : node.data().inputMappings()) {
      String expression = Names.trim(mapping.expression());
      Optional<ItemField> field = activity.get()
          .inputField(mapping.key());
      if (expression.isEmpty() || field.isEmpty()
          || !seen.add(mapping.key())) {
        continue;
      }
      String where = "o campo \"" + titleOf(field.get())
          + "\" da entrada da atividade";
      checked(node, "activity-input-expression", mapping.key(), where,
          expression, context)
          .map(issue -> issue.about(NodeField.INPUT_MAPPINGS))
          .ifPresent(issues::add);
    }
    return issues;
  }

  private static String titleOf(ItemField field) {
    return field.title().isBlank() ? field.name() : field.title();
  }

  private static List<ValidationIssue> fieldKeyIssues(Node node) {
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    int position = 0;
    for (StepField field : node.data().fields()) {
      position++;
      issues.addAll(
          subfieldKeyIssues(node, field, field.nameAt(position)));
      String key = field.key() == null ? "" : Names.trim(field.key());
      if (key.isEmpty()) {
        continue;
      }
      String name = field.nameAt(position);
      if (!DataKeys.isDataKey(key)) {
        issues.add(fieldIssue("field-key-format", node, field, keyText(key)
            + " do campo " + name + BAD_KEY_FORMAT));
      } else if (DataKeys.STEP_DATA.contains(key)) {
        issues.add(fieldIssue("field-key-reserved", node, field,
            keyText(key) + " do campo " + name + " é reservada"));
      } else if (seen.contains(key)) {
        issues.add(fieldIssue("field-key-repeated", node, field,
            keyText(key) + " é usada por mais de um campo"));
      }
      seen.add(key);
    }
    return issues;
  }

  /** As chaves escritas nos subcampos, sem nomes reservados (ADR 0041). */
  private static List<ValidationIssue> subfieldKeyIssues(Node node,
      StepField group, String groupName) {
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    int position = 0;
    for (StepField subfield : group.subfields()) {
      position++;
      String key = subfield.key() == null ? "" : Names.trim(subfield.key());
      if (key.isEmpty()) {
        continue;
      }
      String name = subfield.nameAt(position) + " de " + groupName;
      if (!DataKeys.isDataKey(key)) {
        issues.add(fieldIssue("field-key-format", node, subfield, keyText(key)
            + " do subcampo " + name + BAD_KEY_FORMAT));
      } else if (!seen.add(key)) {
        issues.add(fieldIssue("field-key-repeated", node, subfield,
            keyText(key) + " é usada por mais de um subcampo de "
                + groupName));
      }
    }
    return issues;
  }

  private List<ValidationIssue> initialIssues(Node node,
      DataContext context) {
    List<ValidationIssue> issues = new ArrayList<>();
    int position = 0;
    for (StepField field : node.data().fields()) {
      position++;
      String expression = field.initial() == null
          ? ""
          : Names.trim(field.initial());
      if (expression.isEmpty() || field.isGroup() || field.isFile()) {
        continue;
      }
      String where = "o valor inicial do campo " + field.nameAt(position);
      checked(node, "field-initial", field.id(), where, expression, context)
          .map(issue -> issue.about(NodeField.FIELDS)).ifPresent(issues::add);
    }
    return issues;
  }

  private List<ValidationIssue> ruleIssues(Node node, DataContext context) {
    if (!Boolean.TRUE.equals(node.data().flag(NodeField.AUTOMATIC))) {
      return List.of();
    }
    List<ValidationIssue> issues = new ArrayList<>();
    String defaultBranch = node.data().text(NodeField.DEFAULT_BRANCH_ID);
    boolean hasDefault = false;
    for (Branch branch : node.data().branches()) {
      if (branch.id().equals(defaultBranch)) {
        hasDefault = true;
        continue;
      }
      issues.addAll(conditionIssues(node, branch, context));
    }
    if (!hasDefault) {
      issues.add(nodeIssue("rule-no-default", node,
          "sem caminho padrão, uma pessoa escolhe quando nenhuma condição for "
              + "atendida")
          .warning().about(NodeField.DEFAULT_BRANCH_ID));
    }
    return issues;
  }

  private List<ValidationIssue> conditionIssues(Node node, Branch branch,
      DataContext context) {
    String trimmedLabel = Names.trim(branch.label());
    String name = trimmedLabel.isEmpty() ? "sem nome" : trimmedLabel;
    String expression = branch.condition() == null
        ? ""
        : Names.trim(branch.condition());
    if (expression.isEmpty()) {
      return List.of(itemIssue("rule-missing", node, branch.id(), "o ramo "
          + name + " precisa de uma condição para a decisão seguir sozinha")
          .about(NodeField.BRANCHES));
    }
    String where = "a condição do ramo " + name;
    return checked(node, "rule-condition", branch.id(), where, expression,
        context).map(issue -> List.of(issue.about(NodeField.BRANCHES)))
        .orElse(List.of());
  }

  private List<ValidationIssue> subprocessIssues(Graph graph, Node node,
      DataContext context) {
    if (node.kind() != NodeKind.SUBPROCESS) {
      return List.of();
    }
    List<ValidationIssue> issues = new ArrayList<>(mappingIssues(node,
        context, node.data().dataInputs(), "entrada", "data-input",
        NodeField.DATA_INPUTS));
    Graph inner = node.data().process() == null
        ? null
        : node.data().process().withDeclarations(graph.declarations());
    DataContext innerContext = inner == null
        ? new DataContext(List.of(), declaredInputs(node), null)
        : new DataContext(offeredSteps(inner), declaredInputs(node), null)
            .withChoices(choicesOf(inner));
    issues.addAll(mappingIssues(node, innerContext, node.data().dataOutputs(),
        "saída", "data-output", NodeField.DATA_OUTPUTS));
    return issues;
  }

  private List<ValidationIssue> mappingIssues(Node node, DataContext context,
      List<DataMapping> mappings, String noun, String code, NodeField field) {
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    int position = 0;
    for (DataMapping mapping : mappings) {
      position++;
      String key = Names.trim(mapping.key());
      String name = key.isEmpty()
          ? noun + " " + position
          : noun + " \"" + key + "\"";
      if (!DataKeys.isDataKey(key)) {
        issues.add(itemIssue(code + "-key", node, mapping.id(),
            "a " + name + " precisa de uma chave; " + KEY_FORMAT_TEXT)
            .about(field));
      } else if (seen.contains(key)) {
        issues.add(itemIssue(code + "-repeated", node, mapping.id(),
            keyText(key) + " é usada por mais de uma " + noun)
            .about(field));
      }
      seen.add(key);
      String expression = Names.trim(mapping.expression());
      if (expression.isEmpty()) {
        issues.add(itemIssue(code + "-blank", node, mapping.id(),
            "a " + name + " precisa de uma expressão").about(field));
        continue;
      }
      checked(node, code + "-expression", mapping.id(), "a " + name,
          expression, context).map(issue -> issue.about(field))
          .ifPresent(issues::add);
    }
    return issues;
  }

  private Optional<ValidationIssue> checked(Node node, String code,
      String itemId, String where, String expression, DataContext context) {
    return ExpressionFinding.of(expressions, expression, context)
        .map(finding -> itemIssue(finding.codeOr(code), node, itemId,
            where + ": " + finding.text()).withSeverity(finding.severity()));
  }

  private static String writtenKey(Node node) {
    String key = node.data().text(NodeField.KEY);
    return key == null ? null : Names.trim(key);
  }

  private static String keyText(String key) {
    return "a chave \"" + key + "\"";
  }

  private static ValidationIssue nodeIssue(String code, Node node,
      String text) {
    return ValidationIssue.ofNode(code, node.id(), node.name() + ": " + text
        + ".").about(NodeField.KEY);
  }

  private static ValidationIssue fieldIssue(String code, Node node,
      StepField field, String text) {
    return itemIssue(code, node, field.id(), text).about(NodeField.FIELDS);
  }

  private static ValidationIssue itemIssue(String code, Node node,
      String itemId, String text) {
    return ValidationIssue.ofNodeItem(code, node.id(), itemId,
        node.name() + ": " + text + ".");
  }
}
