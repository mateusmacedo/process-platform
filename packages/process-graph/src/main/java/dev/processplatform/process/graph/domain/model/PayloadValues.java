package dev.processplatform.process.graph.domain.model;

/** O valor de um campo da carga de um erro, no tipo que a estrutura pede. */
final class PayloadValues {

  private PayloadValues() {
  }

  /**
   * O valor no tipo do campo (número sempre como {@code Double}), ou
   * {@code null} quando falta ou não serve.
   */
  static Object fit(ActivityField field, Object value) {
    return switch (field.type()) {
      case TEXT -> value instanceof String text ? text : null;
      case NUMBER -> value instanceof Number number
          && Double.isFinite(number.doubleValue())
              ? number.doubleValue()
              : null;
      case BOOLEAN -> value instanceof Boolean flag ? flag : null;
      case DATE -> value instanceof String date
          && RunFieldValues.isRealDate(date) ? date : null;
      case CHOICE -> value instanceof String option
          && field.options().contains(option) ? option : null;
    };
  }
}
