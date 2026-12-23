package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * As linhas preenchidas de um campo {@code group}, conferidas contra os
 * subcampos dele (ADR 0041).
 *
 * <p>
 * WHY: é pública porque o serviço de tarefas confere as linhas antes de gravar
 * a decisão; com outra leitura, ele e a execução discordariam sobre o mesmo
 * formulário.
 *
 * <p>
 * NOTE: {@code rows} vem pela chave de cada subcampo e fica vazia sem linhas
 * ou com um valor recusado. Um subcampo obrigatório sem valor entra em
 * {@code missing} e não tira a linha, para a regra de exibição continuar a
 * lê-la; só o resultado {@link #ok()} vai para os dados. {@code text} é o da
 * trilha, uma linha de texto por linha do grupo.
 */
public record GroupRows(List<Map<String, Object>> rows, List<String> missing,
    List<String> invalid, String text) {

  private static final String CHECKED_TEXT = "Sim";
  private static final String UNCHECKED_TEXT = "Não";
  private static final String ROW_SEPARATOR = "\n";
  private static final String PART_SEPARATOR = ", ";

  public GroupRows {
    rows = List.copyOf(rows);
    missing = List.copyOf(missing);
    invalid = List.copyOf(invalid);
  }

  /** Nenhum obrigatório sem valor e nenhum valor recusado. */
  public boolean ok() {
    return missing.isEmpty() && invalid.isEmpty();
  }

  /**
   * NOTE: {@code value} é a lista de linhas, cada uma um objeto pelo id do
   * subcampo; sem valor ou vazia, conta como grupo sem linhas.
   */
  public static GroupRows read(StepField group, Object value) {
    if (value == null) {
      return empty(group);
    }
    if (!(value instanceof List<?> lines)
        || lines.size() > StepField.MAX_ROWS) {
      return refused(group);
    }
    if (lines.isEmpty()) {
      return empty(group);
    }
    Reader reader = new Reader(group);
    for (Object line : lines) {
      if (!(line instanceof Map<?, ?> answers)) {
        return refused(group);
      }
      reader.add(answers);
    }
    return reader.result();
  }

  private static GroupRows empty(StepField group) {
    List<String> missing = group.required()
        ? List.of(group.label())
        : List.of();
    return new GroupRows(List.of(), missing, List.of(), "");
  }

  private static GroupRows refused(StepField group) {
    return new GroupRows(List.of(), List.of(), List.of(group.label()), "");
  }

  /** Uma linha em leitura. */
  private static final class Line {

    private final Map<String, Object> data = new LinkedHashMap<>();
    private final List<String> parts = new ArrayList<>();
    private final List<String> missing = new ArrayList<>();
    private final List<String> invalid = new ArrayList<>();
    private boolean filled;

    void read(StepField field, Map<?, ?> answers) {
      RunFieldValues.Reading reading = RunFieldValues.read(field,
          answerOf(field, answers));
      if (reading.state() == RunFieldValues.Reading.State.INVALID
          || isTooLong(field, reading)) {
        invalid.add(field.label());
        filled = true;
      } else if (RunFieldValues.CHECKBOX.equals(field.type())) {
        check(field, Boolean.TRUE.equals(answers.get(field.id())));
      } else if (reading.state() == RunFieldValues.Reading.State.FILLED) {
        put(field, reading.data(), reading.text());
        filled = true;
      } else if (field.required()) {
        missing.add(field.label());
      }
    }

    private static boolean isTooLong(StepField field,
        RunFieldValues.Reading reading) {
      return StepField.TEXT.equals(field.type())
          && reading.text().length() > StepField.MAX_ROW_TEXT;
    }

    private static Map<String, Object> answerOf(StepField field,
        Map<?, ?> answers) {
      return answers.containsKey(field.id())
          ? Collections.singletonMap(field.id(), answers.get(field.id()))
          : Map.of();
    }

    /**
     * NOTE: a caixa sem toque entra como {@code false}, para a expressão ler
     * toda linha do mesmo jeito, e sozinha não preenche a linha.
     */
    private void check(StepField field, boolean checked) {
      put(field, checked, checked ? CHECKED_TEXT : UNCHECKED_TEXT);
      filled = filled || checked;
      if (field.required() && !checked) {
        missing.add(field.label());
      }
    }

    private void put(StepField field, Object value, String shown) {
      data.put(RunFieldValues.keyOf(field), value);
      parts.add(field.label() + ": " + shown);
    }
  }

  /** O que as linhas lidas somam. */
  private static final class Reader {

    private final StepField group;
    private final List<Map<String, Object>> rows = new ArrayList<>();
    private final List<String> texts = new ArrayList<>();
    private final List<String> missing = new ArrayList<>();
    private final List<String> invalid = new ArrayList<>();
    private int number;

    Reader(StepField group) {
      this.group = group;
    }

    void add(Map<?, ?> answers) {
      number++;
      Line line = lineOf(answers);
      String row = group.label() + ", linha " + number;
      if (!line.filled) {
        invalid.add(row);
        return;
      }
      line.missing.forEach(label -> missing.add(row + ": " + label));
      line.invalid.forEach(label -> invalid.add(row + ": " + label));
      rows.add(Collections.unmodifiableMap(line.data));
      texts.add("Linha " + number + ": "
          + String.join(PART_SEPARATOR, line.parts));
    }

    private Line lineOf(Map<?, ?> answers) {
      Line line = new Line();
      for (StepField field : group.subfields()) {
        if (StepField.SUBFIELD_TYPES.contains(field.type())) {
          line.read(field, answers);
        }
      }
      return line;
    }

    GroupRows result() {
      if (!invalid.isEmpty()) {
        return new GroupRows(List.of(), missing, invalid, "");
      }
      return new GroupRows(rows, missing, invalid,
          String.join(ROW_SEPARATOR, texts));
    }
  }
}
