package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * O valor de um campo da carga de um evento ou da mensagem de uma operação, no
 * tipo que a estrutura pede, em qualquer nível dela.
 */
final class PayloadValues {

  private static final String MEMBER = ".";
  private static final int MAX_MISFITS = 10;
  private static final String WRONG_TYPE = ": o valor não é do tipo do campo.";

  private PayloadValues() {
  }

  /**
   * O que serve do valor, {@code null} quando nada serve, e o caminho do que
   * ficou de fora, como as expressões o leem ({@code itens[0].preco}).
   */
  record Fitted(Object value, List<String> misfits) {
  }

  /**
   * O valor do campo, com o objeto e a lista ajustados por dentro.
   *
   * <p>
   * NOTE: o campo de dentro que não serve sai sozinho do objeto; o item que não
   * serve tira a lista inteira, porque sem ele os seguintes mudariam de
   * posição. O que a estrutura não declara fica de fora sem aviso.
   */
  static Fitted fitted(ItemField field, Object value) {
    List<String> misfits = new ArrayList<>();
    Object fitted = fitAt(field, value, field.name(), misfits);
    return new Fitted(fitted, shortened(misfits));
  }

  /** Uma frase para cada caminho que ficou de fora. */
  static List<String> problemsOf(List<String> misfits) {
    return misfits.stream().map(path -> path + WRONG_TYPE).toList();
  }

  /** WHY: uma lista grande com o mesmo erro em cada item encheria o aviso. */
  private static List<String> shortened(List<String> misfits) {
    int more = misfits.size() - MAX_MISFITS;
    if (more <= 0) {
      return List.copyOf(misfits);
    }
    List<String> first = new ArrayList<>(misfits.subList(0, MAX_MISFITS));
    first.add("e mais " + more);
    return List.copyOf(first);
  }

  private static Object fitAt(ItemField field, Object value, String path,
      List<String> misfits) {
    return switch (field) {
      case ActivityField simple ->
        orMisfit(fit(simple, value), value, path, misfits);
      case ObjectField object ->
        members(object.fields(), value, path, misfits);
      case ListField list -> items(list.item(), value, path, misfits);
    };
  }

  private static Object orMisfit(Object fitted, Object value, String path,
      List<String> misfits) {
    if (fitted == null && value != null) {
      misfits.add(path);
    }
    return fitted;
  }

  private static Object members(List<ItemField> fields, Object value,
      String path, List<String> misfits) {
    if (!(value instanceof Map<?, ?> written)) {
      return orMisfit(null, value, path, misfits);
    }
    Map<String, Object> kept = new LinkedHashMap<>();
    for (ItemField field : fields) {
      Object member = fitAt(field, written.get(field.name()),
          path + MEMBER + field.name(), misfits);
      if (member != null) {
        kept.put(field.name(), member);
      }
    }
    return Collections.unmodifiableMap(kept);
  }

  private static Object items(ListField.Item item, Object value, String path,
      List<String> misfits) {
    if (!(value instanceof List<?> written)) {
      return orMisfit(null, value, path, misfits);
    }
    List<Object> kept = new ArrayList<>();
    for (Object one : written) {
      String at = path + "[" + kept.size() + "]";
      Object fitted = one == null ? null : itemAt(item, one, at, misfits);
      if (fitted == null) {
        misfits.add(at);
        return null;
      }
      kept.add(fitted);
    }
    return Collections.unmodifiableList(kept);
  }

  private static Object itemAt(ListField.Item item, Object value, String path,
      List<String> misfits) {
    return switch (item) {
      case ListField.SimpleItem(var type, var options) ->
        fit(type, options, value);
      case ListField.ObjectItem(var fields) -> value instanceof Map<?, ?>
          ? members(fields, value, path, misfits)
          : null;
    };
  }

  /**
   * O valor no tipo do campo (número sempre como {@code Double}), ou
   * {@code null} quando falta ou não serve.
   */
  static Object fit(ActivityField field, Object value) {
    return fit(field.type(), field.options(), value);
  }

  /** {@code options} são os valores aceitos, só na lista fechada. */
  static Object fit(ActivityField.Type type, List<String> options,
      Object value) {
    return switch (type) {
      case TEXT -> value instanceof String text ? text : null;
      case NUMBER -> value instanceof Number number
          && Double.isFinite(number.doubleValue())
              ? number.doubleValue()
              : null;
      case BOOLEAN -> value instanceof Boolean flag ? flag : null;
      case DATE -> value instanceof String date
          && RunFieldValues.isRealDate(date) ? date : null;
      case CHOICE -> value instanceof String option
          && options.contains(option) ? option : null;
    };
  }
}
