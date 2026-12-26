package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Confere os dados que uma execução migrada leva contra a versão de destino:
 * para cada etapa que tem dado levado, os valores são conferidos contra os
 * campos dessa mesma etapa no destino, com a regra que a execução usa ao
 * receber um formulário.
 *
 * <p>
 * WHY: a regra de valor por tipo ({@link RunFieldValues}) é do próprio
 * processo; repetir a conferência na migração deixaria dois critérios, e uma
 * execução migrada aceitaria valor que a execução nova recusaria.
 */
public final class RunMigrationData {

  public static final String INVALID = "data_invalid";
  public static final String MISSING = "data_missing";

  /** Uma etapa com campos recusados, e os nomes deles, por código. */
  public record Problem(String step, String code, List<String> fields) {

    public Problem {
      Objects.requireNonNull(step, "step");
      Objects.requireNonNull(code, "code");
      fields = List.copyOf(fields);
    }
  }

  /** Uma etapa levada: como ela é na versão de origem e o que deixou. */
  public record Carried(RunStep origin, RunStepData data) {

    public Carried {
      Objects.requireNonNull(origin, "origin");
      Objects.requireNonNull(data, "data");
    }
  }

  /** Os nomes dos campos recusados de uma etapa, sem repetição. */
  private record Findings(Set<String> invalid, Set<String> missing) {
  }

  private RunMigrationData() {
  }

  /**
   * Os problemas dos dados levados. Etapa levada que não existe no destino
   * não entra aqui: quem mapeia os nós já a descartou com aviso. O campo que
   * a regra dele oculta no destino não é conferido nem cobrado. No "para
   * cada", cada item é conferido como um formulário, e o campo sai uma vez no
   * problema, seja qual for o número de itens.
   *
   * <p>
   * NOTE: a conferência usa os campos desenhados, e não os do formulário da
   * execução filha ({@link RunStep#formFields()}): a saída calculada da filha
   * pode ser número ou verdadeiro ou falso, e aqueles campos são de texto.
   */
  public static List<Problem> check(RunLevel target,
      Map<String, Carried> carried, ExpressionEngine expressions) {
    Objects.requireNonNull(target, "target");
    List<Problem> problems = new ArrayList<>();
    for (Map.Entry<String, Carried> entry : carried.entrySet()) {
      Optional<RunStep> step = target.step(entry.getKey());
      if (step.isEmpty()) {
        continue;
      }
      RunStep origin = entry.getValue().origin();
      Map<String, Object> values = entry.getValue().data().values();
      Findings found = findingsOf(step.get(), values, expressions);
      boolean unanswered = endedWithoutForm(origin, values, expressions);
      problems.addAll(problemsOf(entry.getKey(), found.invalid(),
          unanswered ? Set.of() : found.missing()));
    }
    return List.copyOf(problems);
  }

  /**
   * A etapa terminou sem ninguém preencher o formulário dela: falta um campo
   * que a própria versão de origem exige.
   *
   * <p>
   * WHY: o prazo vencido e a resolução de um incidente seguem sem os valores;
   * cobrá-los na migração prenderia a execução até numa versão igual.
   */
  private static boolean endedWithoutForm(RunStep origin,
      Map<String, Object> values, ExpressionEngine expressions) {
    return !findingsOf(origin, values, expressions).missing().isEmpty();
  }

  private static Findings findingsOf(RunStep step, Map<String, Object> values,
      ExpressionEngine expressions) {
    Findings found = new Findings(new LinkedHashSet<>(),
        new LinkedHashSet<>());
    for (Map<String, Object> form : formsOf(step, values)) {
      RunFieldValues.Check check = RunFieldValues.check(step.fields(), form,
          expressions);
      StructuredResults.checkKept(check, step, values);
      found.invalid().addAll(check.invalid());
      found.missing().addAll(check.missing());
    }
    return found;
  }

  /**
   * Os formulários que a etapa levou: um ou, no "para cada" e na etapa que se
   * repete, um por posição.
   */
  private static List<Map<String, Object>> formsOf(RunStep step,
      Map<String, Object> values) {
    if (!step.isForEach() && !step.repeats()) {
      return List.of(answersOf(step, values));
    }
    List<Map<String, Object>> items = new ArrayList<>();
    int count = itemCount(values);
    for (int index = 0; index < count; index++) {
      items.add(answersOf(step, itemOf(values, index)));
    }
    return items;
  }

  /**
   * Os valores pelo id do campo.
   *
   * <p>
   * WHY: a execução guarda os valores pela chave do campo, e a leitura do
   * formulário os procura pelo id, também dentro das linhas de um grupo.
   */
  private static Map<String, Object> answersOf(RunStep step,
      Map<String, Object> values) {
    Map<String, Object> answers = new LinkedHashMap<>();
    for (StepField field : step.fields()) {
      Object value = values.get(RunFieldValues.keyOf(field));
      if (value != null) {
        answers.put(field.id(),
            field.isGroup() ? rowsById(field, value) : value);
      }
    }
    return answers;
  }

  /** O que não tem a forma de linhas segue como está, para ser recusado. */
  private static Object rowsById(StepField group, Object value) {
    if (!(value instanceof List<?> rows)) {
      return value;
    }
    List<Object> translated = new ArrayList<>();
    for (Object row : rows) {
      translated.add(row instanceof Map<?, ?> data
          ? rowById(group.subfields(), data)
          : row);
    }
    return translated;
  }

  private static Map<String, Object> rowById(List<StepField> subfields,
      Map<?, ?> data) {
    Map<String, Object> answers = new LinkedHashMap<>();
    for (StepField field : subfields) {
      Object value = data.get(RunFieldValues.keyOf(field));
      if (value != null) {
        answers.put(field.id(), value);
      }
    }
    return answers;
  }

  /**
   * Quantos itens o "para cada" concluiu, por todos os valores levados: o
   * campo que saiu do desenho ainda diz quantos eram.
   *
   * <p>
   * NOTE: sem nenhum valor não há item a conferir, porque a execução guarda
   * do mesmo jeito a coleção vazia e a que ninguém preencheu.
   */
  private static int itemCount(Map<String, Object> values) {
    int count = 0;
    for (Object value : values.values()) {
      count = Math.max(count,
          isColumn(value) ? ((List<?>) value).size() : 1);
    }
    return count;
  }

  /** O que não é lista vale para todos os itens. */
  private static Map<String, Object> itemOf(Map<String, Object> values,
      int index) {
    Map<String, Object> item = new LinkedHashMap<>();
    values.forEach((key, value) -> item.put(key,
        isColumn(value) ? valueAt((List<?>) value, index) : value));
    return item;
  }

  /**
   * A coluna de um resultado, inclusive a de arquivos; as linhas de um grupo
   * não são uma.
   */
  private static boolean isColumn(Object value) {
    return value instanceof List<?> items
        && items.stream().noneMatch(RunMigrationData::isRow);
  }

  private static boolean isRow(Object item) {
    return item instanceof Map && FileReference.of(item).isEmpty();
  }

  private static Object valueAt(List<?> column, int index) {
    return index < column.size() ? column.get(index) : null;
  }

  private static List<Problem> problemsOf(String step, Set<String> invalid,
      Set<String> missing) {
    List<Problem> problems = new ArrayList<>();
    if (!invalid.isEmpty()) {
      problems.add(new Problem(step, INVALID, List.copyOf(invalid)));
    }
    if (!missing.isEmpty()) {
      problems.add(new Problem(step, MISSING, List.copyOf(missing)));
    }
    return problems;
  }
}
