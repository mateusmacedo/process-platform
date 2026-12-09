package dev.playground.process.core.domain.model;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Os valores que uma pessoa preenche ao resolver a etapa, conferidos contra
 * os campos dela como o {@code validateValues} do painel
 * ({@code fields.ts}): todo obrigatório com valor e nenhum valor fora do
 * tipo. Valor de campo que a etapa não tem é ignorado.
 */
final class RunFieldValues {

  static final String CHECKBOX = "checkbox";
  static final String NUMBER = "number";
  static final String DATE = "date";

  private static final String CHECKED_TEXT = "Sim";
  private static final String UNCHECKED_TEXT = "Não";
  private static final Pattern DATE_ONLY = Pattern
      .compile("^(\\d{4})-(\\d{2})-(\\d{2})$");
  private static final Pattern DECIMAL = Pattern
      .compile("^[+-]?(\\d+(\\.\\d*)?|\\.\\d+)([eE][+-]?\\d+)?$");

  private RunFieldValues() {
  }

  /**
   * O resultado da conferência: os valores aceitos, como a trilha os mostra
   * e com o tipo do campo pela chave, ou os rótulos dos obrigatórios sem
   * valor e dos que fogem do tipo.
   */
  record Check(List<RunEffect.Entry> entries, Map<String, Object> data,
      List<String> missing, List<String> invalid) {

    boolean ok() {
      return missing.isEmpty() && invalid.isEmpty();
    }

    /** A recusa com as duas frases do painel, na ordem. */
    RunRefusal refusal() {
      List<String> sentences = new ArrayList<>();
      if (!missing.isEmpty()) {
        sentences.add("Preencha os campos obrigatórios: "
            + String.join(", ", missing) + ".");
      }
      if (!invalid.isEmpty()) {
        sentences.add("Corrija o valor dos campos: "
            + String.join(", ", invalid) + ".");
      }
      String code = missing.isEmpty() ? "invalid-fields" : "missing-fields";
      return new RunRefusal(code, String.join(" ", sentences));
    }
  }

  /** A leitura de um valor: vazio, recusado pelo tipo ou aceito. */
  private record Reading(State state, String text, Object data) {

    enum State {
      EMPTY,
      INVALID,
      FILLED
    }

    static final Reading EMPTY = new Reading(State.EMPTY, "", null);
    static final Reading INVALID = new Reading(State.INVALID, "", null);

    static Reading filled(String text, Object data) {
      return new Reading(State.FILLED, text, data);
    }
  }

  static Check check(List<StepField> fields, Map<String, Object> values) {
    List<RunEffect.Entry> entries = new ArrayList<>();
    Map<String, Object> data = new LinkedHashMap<>();
    List<String> missing = new ArrayList<>();
    List<String> invalid = new ArrayList<>();
    for (StepField field : fields) {
      Reading reading = read(field, values.containsKey(field.id()),
          values.get(field.id()));
      if (reading.state() == Reading.State.FILLED) {
        entries.add(new RunEffect.Entry(field.label(), reading.text()));
        data.put(keyOf(field), reading.data());
      } else if (reading.state() == Reading.State.INVALID) {
        invalid.add(field.label());
      } else if (field.required()) {
        missing.add(field.label());
      }
    }
    return new Check(entries, data, missing, invalid);
  }

  /** Nome do campo nos dados da execução: a chave ou, sem ela, o id. */
  static String keyOf(StepField field) {
    return field.key() == null ? field.id() : field.key();
  }

  /** Número decimal escrito, como o tipo número aceita; finito. */
  static boolean isNumber(String text) {
    return DECIMAL.matcher(text).matches()
        && Double.isFinite(Double.parseDouble(text));
  }

  static boolean isDateText(String text) {
    return DATE_ONLY.matcher(text).matches();
  }

  private static Reading read(StepField field, boolean present,
      Object value) {
    if (CHECKBOX.equals(field.type())) {
      return readCheckbox(field, present, value);
    }
    if (!present) {
      return Reading.EMPTY;
    }
    if (value instanceof Number number && NUMBER.equals(field.type())) {
      return readNumber(number.doubleValue());
    }
    if (!(value instanceof String written)) {
      return Reading.INVALID;
    }
    String text = Names.trim(written);
    return text.isEmpty() ? Reading.EMPTY : readText(field, text);
  }

  /**
   * NOTE: a caixa obrigatória só vale marcada; desmarcada, conta como sem
   * valor.
   */
  private static Reading readCheckbox(StepField field, boolean present,
      Object value) {
    if (!present) {
      return Reading.EMPTY;
    }
    if (!(value instanceof Boolean checked)) {
      return Reading.INVALID;
    }
    if (checked) {
      return Reading.filled(CHECKED_TEXT, true);
    }
    return field.required()
        ? Reading.EMPTY
        : Reading.filled(UNCHECKED_TEXT, false);
  }

  private static Reading readNumber(double amount) {
    if (!Double.isFinite(amount)) {
      return Reading.INVALID;
    }
    return Reading.filled(RunNumbers.text(amount), amount);
  }

  /**
   * NOTE: nos dados a data segue como {@code AAAA-MM-DD}, que compara certo
   * como texto; na trilha, como {@code DD/MM/AAAA}.
   */
  private static Reading readText(StepField field, String text) {
    if (NUMBER.equals(field.type())) {
      return isNumber(text)
          ? Reading.filled(text, Double.parseDouble(text))
          : Reading.INVALID;
    }
    if (DATE.equals(field.type())) {
      String shown = calendarDate(text);
      return shown == null ? Reading.INVALID : Reading.filled(shown, text);
    }
    if (StepField.CHOICE.equals(field.type())) {
      boolean listed = field.options() != null
          && field.options().contains(text);
      return listed ? Reading.filled(text, text) : Reading.INVALID;
    }
    return Reading.filled(text, text);
  }

  /** A data do calendário em {@code DD/MM/AAAA}, ou {@code null}. */
  private static String calendarDate(String text) {
    Matcher match = DATE_ONLY.matcher(text);
    if (!match.matches()) {
      return null;
    }
    try {
      LocalDate.of(Integer.parseInt(match.group(1)),
          Integer.parseInt(match.group(2)), Integer.parseInt(match.group(3)));
    } catch (DateTimeException e) {
      return null;
    }
    return match.group(3) + "/" + match.group(2) + "/" + match.group(1);
  }
}
