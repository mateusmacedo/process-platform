package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * O campo com estrutura declarada como a tarefa o mostra: cada campo de dentro
 * de um objeto vira um campo, com o caminho no rótulo ({@code Cliente: Nome}),
 * e a lista de objetos vira um grupo, com uma linha por item.
 *
 * <p>
 * WHY: a tarefa mostra os mesmos tipos de campo que um formulário recolhe, e
 * um tipo novo obrigaria o contrato da tarefa, o serviço dela e a tela a
 * conhecer objetos.
 */
final class StructuredFields {

  private static final String PATH = ".";
  private static final String WITHIN = ": ";
  private static final String BETWEEN_VALUES = ", ";
  private static final String BETWEEN_ITEMS = "; ";
  private static final String CUT = "…";
  private static final int MAX_ENTRY_TEXT = 500;

  private StructuredFields() {
  }

  /** O campo que não é um objeto, com o caminho até ele e o valor dele. */
  private record Leaf(String id, String label, ItemField field,
      Object value) {
  }

  /**
   * Os campos do valor, na ordem da estrutura; sem os que não têm valor e sem a
   * lista de objetos que não têm campo, porque o grupo dela não teria colunas.
   */
  static List<TaskData.Field> of(ItemField field, Object value) {
    List<Leaf> leaves = new ArrayList<>();
    collect(field, "", "", value, leaves);
    List<TaskData.Field> shown = new ArrayList<>();
    for (Leaf leaf : leaves) {
      if (leaf.value() != null && hasColumns(leaf.field())) {
        shown.add(fieldOf(leaf));
      }
    }
    return shown;
  }

  /**
   * Os campos do valor como a trilha da execução os mostra, um texto por campo.
   *
   * <p>
   * WHY: o texto tem limite porque os dados da etapa já guardam o valor
   * inteiro, e uma lista longa por extenso passaria do que um registro aceita.
   */
  static List<RunEffect.Entry> entriesOf(ItemField field, Object value) {
    List<Leaf> leaves = new ArrayList<>();
    collect(field, "", "", value, leaves);
    return leaves.stream().filter(leaf -> leaf.value() != null)
        .map(leaf -> new RunEffect.Entry(leaf.label(),
            shortened(textOf(leaf))))
        .toList();
  }

  private static String shortened(String text) {
    return text.length() <= MAX_ENTRY_TEXT
        ? text
        : text.substring(0, MAX_ENTRY_TEXT) + CUT;
  }

  private static boolean hasColumns(ItemField field) {
    return !(field instanceof ListField list)
        || !(list.item() instanceof ListField.ObjectItem(var fields))
        || !columnsOf(fields).isEmpty();
  }

  private static List<TaskData.Subfield> columnsOf(List<ItemField> fields) {
    List<Leaf> columns = new ArrayList<>();
    collectWithin(fields, "", "", Map.of(), columns);
    return columns.stream()
        .map(column -> new TaskData.Subfield(column.id(), column.label(),
            typeOf(column.field())))
        .toList();
  }

  private static void collect(ItemField field, String ownerId,
      String ownerLabel, Object value, List<Leaf> leaves) {
    String id = ownerId + field.name();
    String label = ownerLabel + labelOf(field);
    if (field instanceof ObjectField object) {
      Map<?, ?> members = value instanceof Map<?, ?> filled
          ? filled
          : Map.of();
      collectWithin(object.fields(), id + PATH, label + WITHIN, members,
          leaves);
    } else {
      leaves.add(new Leaf(id, label, field, value));
    }
  }

  private static void collectWithin(List<ItemField> fields, String ownerId,
      String ownerLabel, Map<?, ?> members, List<Leaf> leaves) {
    for (ItemField field : fields) {
      collect(field, ownerId, ownerLabel, members.get(field.name()), leaves);
    }
  }

  static String labelOf(ItemField field) {
    return field.title().isBlank() ? field.name() : field.title();
  }

  private static TaskData.Field fieldOf(Leaf leaf) {
    if (leaf.field() instanceof ListField list
        && leaf.value() instanceof List<?> items) {
      return switch (list.item()) {
        case ListField.SimpleItem item -> listOf(leaf, item, items);
        case ListField.ObjectItem(var fields) -> groupOf(leaf, fields, items);
      };
    }
    return TaskData.Field.plain(leaf.id(), leaf.label(), typeOf(leaf.field()),
        leaf.value());
  }

  private static String typeOf(ItemField field) {
    return field instanceof ActivityField simple
        ? simple.type().stepFieldType()
        : StepField.TEXT;
  }

  /**
   * NOTE: os itens de uma lista mostrada são textos, números ou datas; o
   * verdadeiro ou falso aparece por extenso.
   */
  private static TaskData.Field listOf(Leaf leaf, ListField.SimpleItem item,
      List<?> items) {
    return switch (item.type()) {
      case NUMBER, DATE -> new TaskData.Field(leaf.id(), leaf.label(),
          StepField.LIST, item.type().stepFieldType(), List.of(), items);
      case TEXT, CHOICE, BOOLEAN -> new TaskData.Field(leaf.id(),
          leaf.label(), StepField.LIST, StepField.TEXT, List.of(),
          textsOf(item, items));
    };
  }

  private static TaskData.Field groupOf(Leaf leaf, List<ItemField> fields,
      List<?> items) {
    List<Object> rows = new ArrayList<>();
    for (Object item : items) {
      rows.add(rowOf(fields, item));
    }
    return new TaskData.Field(leaf.id(), leaf.label(), StepField.GROUP, null,
        columnsOf(fields), Collections.unmodifiableList(rows));
  }

  private static Map<String, Object> rowOf(List<ItemField> fields,
      Object item) {
    List<Leaf> cells = new ArrayList<>();
    collectWithin(fields, "", "",
        item instanceof Map<?, ?> members ? members : Map.of(), cells);
    Map<String, Object> row = new LinkedHashMap<>();
    for (Leaf cell : cells) {
      if (cell.value() != null) {
        row.put(cell.id(), cell.field() instanceof ListField list
            ? textOf(list, cell.value())
            : cell.value());
      }
    }
    return Collections.unmodifiableMap(row);
  }

  /** A lista de dentro de uma linha, por extenso: a célula não tem linhas. */
  private static String textOf(ListField list, Object value) {
    if (!(value instanceof List<?> items)) {
      return String.valueOf(value);
    }
    return switch (list.item()) {
      case ListField.SimpleItem item ->
        String.join(BETWEEN_VALUES, textsOf(item, items));
      case ListField.ObjectItem(var fields) -> items.stream()
          .map(item -> textOf(fields, item))
          .collect(Collectors.joining(BETWEEN_ITEMS));
    };
  }

  private static String textOf(List<ItemField> fields, Object item) {
    List<Leaf> parts = new ArrayList<>();
    collectWithin(fields, "", "",
        item instanceof Map<?, ?> members ? members : Map.of(), parts);
    return parts.stream().filter(part -> part.value() != null)
        .map(part -> part.label() + WITHIN + textOf(part))
        .collect(Collectors.joining(BETWEEN_VALUES));
  }

  private static String textOf(Leaf part) {
    return switch (part.field()) {
      case ActivityField simple ->
        textOf(simple.type(), simple.options(), part.value());
      case ListField list -> textOf(list, part.value());
      case ObjectField object -> String.valueOf(part.value());
    };
  }

  private static List<String> textsOf(ListField.SimpleItem item,
      List<?> items) {
    return items.stream()
        .map(value -> textOf(item.type(), item.options(), value)).toList();
  }

  /** O valor como a tela da execução o escreve, com a data em dia/mês/ano. */
  private static String textOf(ActivityField.Type type, List<String> options,
      Object value) {
    StepField field = new ActivityField("valor", "", type, false, options)
        .asResultField();
    return RunFieldValues.read(field, Map.of(field.id(), value)).text();
  }
}
