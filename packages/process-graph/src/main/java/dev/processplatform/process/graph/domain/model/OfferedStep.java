package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

/**
 * Um nó que produz dados para os seguintes, com a chave pela qual as
 * expressões o leem e as chaves dos dados que oferece, como no editor
 * ({@code data-catalog.ts}).
 *
 * <p>
 * NOTE: {@code structure} são os campos do dado que tem uma estrutura
 * declarada, a carga de um evento e a resposta de uma operação importada, e é
 * vazia nos demais.
 */
public record OfferedStep(String nodeId, String key, String name,
    List<String> data, List<ItemField> structure) {

  /** Tipos que escolhem um caminho e por isso oferecem a saída seguida. */
  private static final Set<NodeKind> CHOICE_KINDS = Set.of(NodeKind.DECISION,
      NodeKind.INCLUSIVE_SPLIT, NodeKind.WAIT_EVENT, NodeKind.APPROVAL);

  public OfferedStep {
    data = List.copyOf(data);
    structure = List.copyOf(structure);
  }

  /** O nó cujos dados não têm uma estrutura declarada. */
  public OfferedStep(String nodeId, String key, String name,
      List<String> data) {
    this(nodeId, key, name, data, List.of());
  }

  private static OfferedStep captured(Node node, String key,
      Optional<ItemDeclaration> item) {
    List<ItemField> fields = item.map(ItemDeclaration::fields)
        .orElse(List.of());
    return new OfferedStep(node.id(), key, node.name(),
        fields.stream().map(ItemField::name).toList(), fields);
  }

  /**
   * Os nós do nível que têm chave, com os dados de cada um, lendo os campos
   * a preencher desenhados, como nas semânticas 1 e 2.
   */
  public static List<OfferedStep> of(Graph graph) {
    return of(graph, Semantics.FIRST, ActivityTypes.none());
  }

  /**
   * Os nós do nível que têm chave, com os dados de cada um na semântica dada:
   * no bloco que executa uma atividade do catálogo, as propriedades da saída
   * dela ({@link ActivityBlocks#activityResult}).
   */
  public static List<OfferedStep> of(Graph graph, Semantics semantics,
      ActivityTypes activities) {
    Map<String, String> keys = stepKeys(graph);
    List<OfferedStep> steps = new ArrayList<>();
    for (Node node : graph.nodes()) {
      String key = keys.get(node.id());
      if (key != null) {
        List<String> results = resultData(node, semantics,
            graph.declarations(), activities);
        steps.add(new OfferedStep(node.id(), key, node.name(),
            offeredData(node, results), answeredStructure(node, semantics,
                graph.declarations(), activities)));
      }
      if (semantics.runsErrorEvents()) {
        steps.addAll(capturedData(node, graph.declarations()));
      }
    }
    return steps;
  }

  /**
   * Os campos da resposta da operação que o bloco chama. Na atividade comum, a
   * saída é do catálogo, só com campos simples, e não há o que descer.
   */
  private static List<ItemField> answeredStructure(Node node,
      Semantics semantics, Declarations declarations,
      ActivityTypes activities) {
    boolean guided = ActivityBlocks.activityOf(node).flatMap(activities::find)
        .filter(ActivityType::guidedByOperation).isPresent();
    return guided
        ? ActivityBlocks
            .activityOutput(node, semantics, declarations, activities)
            .orElse(List.of())
        : List.of();
  }

  /**
   * O que um evento de captura entrega: um bloco por saída declarada, com os
   * campos da estrutura capturada; e o que a tarefa de recebimento guarda.
   */
  private static List<OfferedStep> capturedData(Node node,
      Declarations declarations) {
    List<OfferedStep> captured = new ArrayList<>();
    MessageTasks.outputKeyOf(node).ifPresent(
        key -> captured.add(captured(node, key, MessageTasks
            .messageOf(node, declarations)
            .flatMap(declarations::structureOf))));
    List<EventDefinition> definitions = EventDefinitions.of(node,
        declarations);
    for (EventOutput output : node.data().eventOutputs()) {
      String key = Names.trim(output.key());
      if (!DataKeys.isDataKey(key)) {
        continue;
      }
      for (EventDefinition definition : definitions) {
        if (definition.id().equals(output.definitionId())) {
          captured.add(captured(node, key,
              declarations.structureOf(definition)));
          break;
        }
      }
    }
    return captured;
  }

  public boolean offers(String dataKey) {
    return data.contains(dataKey);
  }

  /**
   * O caminho por dentro do dado que a estrutura declarada não tem, ou vazio
   * quando ela o tem ou não há uma.
   */
  public Optional<String> unknownWithin(List<String> path) {
    if (structure.isEmpty()) {
      return Optional.empty();
    }
    StructurePath reading = StructurePath.of(structure, path);
    return reading.field().isPresent()
        ? Optional.empty()
        : Optional.of(reading.read());
  }

  /**
   * A chave de cada nó com chave, pelo id: a escrita, quando serve, ou a
   * sugerida pelo título; a repetida ganha um número, na ordem do desenho.
   * As chaves escritas nas saídas dos eventos de captura e na tarefa de
   * recebimento ficam reservadas.
   */
  private static Map<String, String> stepKeys(Graph graph) {
    Map<String, String> keys = new LinkedHashMap<>();
    Set<String> taken = capturedKeys(graph);
    for (Node node : graph.nodes()) {
      if (!node.type().hasDataKey()) {
        continue;
      }
      String written = trimmedOrNull(node.data().text(NodeField.KEY));
      String base = DataKeys.isDataKey(written)
          ? written
          : DataKeys.suggest(node.name());
      String key = DataKeys.unique(base, taken);
      taken.add(key);
      keys.put(node.id(), key);
    }
    return keys;
  }

  private static Set<String> capturedKeys(Graph graph) {
    Set<String> keys = new HashSet<>();
    for (Node node : graph.nodes()) {
      MessageTasks.outputKeyOf(node).ifPresent(keys::add);
      for (EventOutput output : node.data().eventOutputs()) {
        String key = Names.trim(output.key());
        if (DataKeys.isDataKey(key)) {
          keys.add(key);
        }
      }
    }
    return keys;
  }

  /**
   * As chaves dos campos de lista do nó, que um "para cada" pode ler como
   * fonte (ADR 0041).
   */
  public static List<String> listKeys(Node node) {
    List<StepField> fields = node.data().fields();
    Map<String, String> keys = fieldKeys(fields);
    List<String> lists = new ArrayList<>();
    for (StepField field : fields) {
      if (field.isList()) {
        lists.add(keys.get(field.id()));
      }
    }
    return lists;
  }

  /**
   * As chaves dos campos de lista do resultado do nó na semântica dada. Na
   * atividade, só a resposta de uma operação importada tem lista, e serve a de
   * textos, números ou datas, os itens que o "para cada" lê (ADR 0041). Na
   * etapa que se repete, cada dado é uma lista.
   */
  public static List<String> listKeys(Node node, Semantics semantics,
      Declarations declarations, ActivityTypes activities) {
    Optional<List<ItemField>> output = ActivityBlocks.activityOutput(node,
        semantics, declarations, activities);
    if (output.isPresent()) {
      return output.get().stream().filter(OfferedStep::isItemSource)
          .map(ItemField::name).toList();
    }
    if (RepeatedSteps.isRepeated(node)) {
      return offeredData(node, fieldData(node.data().fields()));
    }
    return listKeys(node);
  }

  private static boolean isItemSource(ItemField field) {
    return field instanceof ListField list
        && list.item() instanceof ListField.SimpleItem item
        && item.type() != ActivityField.Type.BOOLEAN;
  }

  /** A chave de cada campo, pelo id do campo, com as do motor reservadas. */
  public static Map<String, String> fieldKeys(List<StepField> fields) {
    return keysBeyond(DataKeys.STEP_DATA, fields);
  }

  /**
   * A chave de cada subcampo, pelo id, única dentro do grupo: a linha não tem
   * os dados do motor, e por isso nenhum nome é reservado.
   */
  public static Map<String, String> subfieldKeys(List<StepField> subfields) {
    return keysBeyond(List.of(), subfields);
  }

  private static Map<String, String> keysBeyond(
      Collection<String> reserved,
      List<StepField> fields) {
    Map<String, String> keys = new LinkedHashMap<>();
    Set<String> taken = new HashSet<>(reserved);
    int position = 0;
    for (StepField field : fields) {
      position++;
      String written = trimmedOrNull(field.key());
      String base = DataKeys.isDataKey(written)
          ? written
          : DataKeys.suggest(field.nameAt(position));
      String key = DataKeys.unique(base, taken);
      taken.add(key);
      keys.put(field.id(), key);
    }
    return keys;
  }

  /**
   * As chaves do resultado da etapa: o nome de cada propriedade da saída da
   * atividade ou a chave de cada campo a preencher desenhado. O envio que a
   * plataforma publica não abre formulário e não deixa resultado.
   */
  private static boolean answersDrawnFields(Node node, Semantics semantics) {
    return node.type().hasStepFields()
        && !MessageTasks.publishes(node, semantics);
  }

  /**
   * Os campos desenhados cujo valor o bloco deixa no resultado, pela chave
   * dele: o bloco que devolve a saída de uma atividade e o envio que a
   * plataforma publica não têm nenhum.
   */
  public static Map<String, List<StepField>> drawnResults(Graph graph,
      Semantics semantics, ActivityTypes activities) {
    Map<String, String> keys = stepKeys(graph);
    Map<String, List<StepField>> drawn = new LinkedHashMap<>();
    for (Node node : graph.nodes()) {
      String key = keys.get(node.id());
      if (key != null && answersDrawnFields(node, semantics) && ActivityBlocks
          .activityOutput(node, semantics, graph.declarations(), activities)
          .isEmpty()) {
        drawn.put(key, node.data().fields());
      }
    }
    return drawn;
  }

  private static List<String> resultData(Node node, Semantics semantics,
      Declarations declarations, ActivityTypes activities) {
    Optional<List<ItemField>> output = ActivityBlocks.activityOutput(node,
        semantics, declarations, activities);
    if (output.isPresent()) {
      return output.get().stream().map(ItemField::name).toList();
    }
    if (!answersDrawnFields(node, semantics)) {
      return List.of();
    }
    return fieldData(node.data().fields());
  }

  private static List<String> offeredData(Node node, List<String> results) {
    List<String> data = new ArrayList<>(results);
    if (node.kind() == NodeKind.SUBPROCESS) {
      data.addAll(outputData(node.data().dataOutputs()));
    }
    if (CHOICE_KINDS.contains(node.kind())) {
      data.add(DataKeys.EXIT);
    }
    if (node.kind() == NodeKind.APPROVAL || RepeatedSteps.isRepeated(node)) {
      data.add(DataKeys.NOTE);
    }
    return data;
  }

  private static List<String> fieldData(List<StepField> fields) {
    Map<String, String> keys = fieldKeys(fields);
    List<String> data = new ArrayList<>();
    for (StepField field : fields) {
      data.add(keys.get(field.id()));
    }
    return data;
  }

  private static List<String> outputData(List<DataMapping> outputs) {
    List<String> data = new ArrayList<>();
    for (DataMapping mapping : outputs) {
      String key = Names.trim(mapping.key());
      if (DataKeys.isDataKey(key) && !data.contains(key)) {
        data.add(key);
      }
    }
    return data;
  }

  private static String trimmedOrNull(String value) {
    return value == null ? null : Names.trim(value);
  }
}
