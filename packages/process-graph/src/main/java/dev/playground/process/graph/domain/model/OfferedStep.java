package dev.playground.process.graph.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Um nó que produz dados para os seguintes, com a chave pela qual as
 * expressões o leem e as chaves dos dados que oferece, como no editor
 * ({@code data-catalog.ts}).
 */
public record OfferedStep(String nodeId, String key, String name,
    List<String> data) {

  /** Tipos que escolhem um caminho e por isso oferecem a saída seguida. */
  private static final Set<NodeKind> CHOICE_KINDS = Set.of(NodeKind.DECISION,
      NodeKind.INCLUSIVE_SPLIT, NodeKind.WAIT_EVENT, NodeKind.APPROVAL);

  public OfferedStep {
    data = List.copyOf(data);
  }

  /** Os nós do nível que têm chave, com os dados de cada um. */
  public static List<OfferedStep> of(Graph graph) {
    Map<String, String> keys = stepKeys(graph);
    List<OfferedStep> steps = new ArrayList<>();
    for (Node node : graph.nodes()) {
      String key = keys.get(node.id());
      if (key != null) {
        steps.add(new OfferedStep(node.id(), key, node.name(),
            offeredData(node)));
      }
    }
    return steps;
  }

  public boolean offers(String dataKey) {
    return data.contains(dataKey);
  }

  /**
   * A chave de cada nó com chave, pelo id: a escrita, quando serve, ou a
   * sugerida pelo título; a repetida ganha um número, na ordem do desenho.
   */
  private static Map<String, String> stepKeys(Graph graph) {
    Map<String, String> keys = new LinkedHashMap<>();
    Set<String> taken = new HashSet<>();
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

  /** A chave de cada campo, pelo id do campo, com as do motor reservadas. */
  static Map<String, String> fieldKeys(List<StepField> fields) {
    Map<String, String> keys = new LinkedHashMap<>();
    Set<String> taken = new HashSet<>(DataKeys.STEP_DATA);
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

  private static List<String> offeredData(Node node) {
    List<String> data = new ArrayList<>();
    if (node.type().hasStepFields()) {
      data.addAll(fieldData(node.data().fields()));
    }
    if (node.kind() == NodeKind.SUBPROCESS) {
      data.addAll(outputData(node.data().dataOutputs()));
    }
    if (CHOICE_KINDS.contains(node.kind())) {
      data.add(DataKeys.EXIT);
    }
    if (node.kind() == NodeKind.APPROVAL) {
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
