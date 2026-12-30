package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Os valores que uma pessoa preenche ao resolver a etapa, conferidos contra
 * os campos dela como o {@code validateValues} do painel
 * ({@code fields.ts}): cada campo obrigatório com valor e nenhum valor fora
 * do tipo. Valor de campo que a etapa não tem, ou que está oculto
 * ({@link FormVisibility}), é ignorado.
 *
 * <p>
 * NOTE: o grupo é lido pelo {@link GroupRows}. O valor da lista é uma lista
 * de até {@link StepField#MAX_ITEMS} itens, cada um pela regra do tipo do
 * item; a lista vazia conta como sem valor, e um item fora do tipo recusa a
 * lista inteira (ADR 0041). O valor do campo de arquivo é a referência que o
 * {@code task} montou ({@link FileReference}).
 */
final class RunFieldValues {

  static final String CHECKBOX = "checkbox";
  static final String NUMBER = "number";
  static final String DATE = "date";

  private static final String CHECKED_TEXT = "Sim";
  private static final String ITEM_SEPARATOR = ", ";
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
  record Reading(State state, String text, Object data) {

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

  /** Os valores contra os campos que aparecem com essas respostas. */
  static Check check(List<StepField> fields, Map<String, Object> values,
      ExpressionEngine expressions) {
    FormVisibility.View view = FormVisibility.read(fields, values,
        expressions);
    return checkShown(view, values);
  }

  /** Os valores contra campos que já se sabe que aparecem. */
  static Check checkShown(List<StepField> fields,
      Map<String, Object> values) {
    return checkShown(new FormVisibility.View(fields, Map.of()), values);
  }

  private static Check checkShown(FormVisibility.View view,
      Map<String, Object> values) {
    List<RunEffect.Entry> entries = new ArrayList<>();
    Map<String, Object> data = new LinkedHashMap<>();
    List<String> missing = new ArrayList<>();
    List<String> invalid = new ArrayList<>();
    Check check = new Check(entries, data, missing, invalid);
    for (StepField field : view.fields()) {
      if (field.isGroup()) {
        checkGroup(check, field, values.get(field.id()), view.rowsOf(field));
      } else {
        checkValue(check, field, read(field, values));
      }
    }
    return check;
  }

  private static void checkValue(Check check, StepField field,
      Reading reading) {
    if (reading.state() == Reading.State.FILLED) {
      accept(check, field, reading.text(), reading.data());
    } else if (reading.state() == Reading.State.INVALID) {
      check.invalid().add(field.label());
    } else if (field.required()) {
      check.missing().add(field.label());
    }
  }

  private static void checkGroup(Check check, StepField field, Object value,
      RowRules rules) {
    GroupRows group = GroupRows.read(field, value, rules);
    check.missing().addAll(group.missing());
    check.invalid().addAll(group.invalid());
    if (group.ok() && !group.rows().isEmpty()) {
      accept(check, field, group.text(), group.rows());
    }
  }

  private static void accept(Check check, StepField field, String text,
      Object data) {
    check.entries().add(new RunEffect.Entry(field.label(), text));
    check.data().put(keyOf(field), data);
  }

  /**
   * A resposta como a regra que mostra um campo a lê, pela mesma leitura da
   * conferência; vazia sem resposta ou com valor fora do tipo.
   *
   * <p>
   * NOTE: a caixa sem toque, ou desmarcada, responde {@code false}, mesmo
   * quando a conferência a cobra por ser obrigatória.
   */
  static Optional<Object> answerOf(StepField field,
      Map<String, Object> values) {
    return answerOf(field, values, RowRules.ALL);
  }

  static Optional<Object> answerOf(StepField field,
      Map<String, Object> values, RowRules rules) {
    if (field.isGroup()) {
      return Optional
          .of(GroupRows.read(field, values.get(field.id()), rules).rows())
          .filter(rows -> !rows.isEmpty()).map(FileReference::asRead);
    }
    Reading reading = read(field, values);
    boolean unchecked = CHECKBOX.equals(field.type())
        && reading.state() == Reading.State.EMPTY;
    return unchecked
        ? Optional.of(false)
        : Optional.ofNullable(FileReference.asRead(reading.data()));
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

  /** {@code AAAA-MM-DD} de um dia que existe no calendário. */
  static boolean isRealDate(String text) {
    return calendarDate(text) != null;
  }

  static Reading read(StepField field, Map<String, Object> values) {
    boolean present = values.containsKey(field.id());
    Object value = values.get(field.id());
    if (CHECKBOX.equals(field.type())) {
      return readCheckbox(field, present, value);
    }
    if (!present) {
      return Reading.EMPTY;
    }
    if (field.isList()) {
      return readList(field, value);
    }
    if (field.isFile()) {
      return readFile(field, value);
    }
    if (value instanceof Number number && NUMBER.equals(field.type())) {
      return readNumber(number.doubleValue());
    }
    if (!(value instanceof String written)) {
      return Reading.INVALID;
    }
    String text = Names.trim(written);
    return text.isEmpty()
        ? Reading.EMPTY
        : readText(field.type(), field.options(), text);
  }

  /**
   * NOTE: na trilha, os itens aparecem juntos, separados por vírgula, cada um
   * como o campo simples do mesmo tipo aparece.
   */
  private static Reading readList(StepField field, Object value) {
    if (field.lacksItemType() || !(value instanceof List<?> items)) {
      return Reading.INVALID;
    }
    if (items.isEmpty()) {
      return Reading.EMPTY;
    }
    if (items.size() > StepField.MAX_ITEMS) {
      return Reading.INVALID;
    }
    List<String> shown = new ArrayList<>();
    List<Object> data = new ArrayList<>();
    for (Object item : items) {
      Reading reading = readItem(field.itemType(), item);
      if (reading.state() != Reading.State.FILLED) {
        return Reading.INVALID;
      }
      shown.add(reading.text());
      data.add(reading.data());
    }
    return Reading.filled(String.join(ITEM_SEPARATOR, shown),
        List.copyOf(data));
  }

  /** Na trilha aparece o nome do arquivo; nos dados, a referência. */
  private static Reading readFile(StepField field, Object value) {
    Optional<FileReference> file = FileReference.of(value)
        .filter(sent -> !field.lacksFileRules() && field.file().accepts(sent));
    return file
        .map(sent -> Reading.filled(sent.name(), sent.toValue()))
        .orElse(Reading.INVALID);
  }

  /** Um item da lista: sem valor, o item em branco é recusado. */
  private static Reading readItem(String itemType, Object item) {
    if (item instanceof Number number && NUMBER.equals(itemType)) {
      return readNumber(number.doubleValue());
    }
    if (!(item instanceof String written)) {
      return Reading.INVALID;
    }
    String text = Names.trim(written);
    return text.isEmpty() ? Reading.INVALID : readText(itemType, null, text);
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
    if (!(value instanceof Boolean)) {
      return Reading.INVALID;
    }
    if (Boolean.TRUE.equals(value)) {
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
  private static Reading readText(String type, List<String> options,
      String text) {
    if (NUMBER.equals(type)) {
      return isNumber(text)
          ? Reading.filled(text, Double.parseDouble(text))
          : Reading.INVALID;
    }
    if (DATE.equals(type)) {
      String shown = calendarDate(text);
      return shown == null ? Reading.INVALID : Reading.filled(shown, text);
    }
    if (StepField.CHOICE.equals(type)) {
      boolean listed = options != null && options.contains(text);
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
    String year = match.group(1);
    String month = match.group(2);
    String day = match.group(3);
    boolean real = CalendarText.isRealDate(Integer.parseInt(year),
        Integer.parseInt(month), Integer.parseInt(day));
    return real ? day + "/" + month + "/" + year : null;
  }
}
