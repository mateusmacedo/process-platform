package dev.processplatform.assistance.persistence;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Update;

/**
 * Aplica uma escrita capturada a um item, como a tabela faria, para o teste ler
 * de volta sem depender dos nomes dos atributos. Cobre {@code SET a = v} e
 * {@code ADD a v}.
 */
final class TableExpressions {

  private static final Pattern KEYWORD = Pattern
      .compile("\\b(SET|ADD|REMOVE)\\b");

  private TableExpressions() {
  }

  static Map<String, AttributeValue> applied(Update update,
      Map<String, AttributeValue> before) {
    Map<String, AttributeValue> item = new HashMap<>(before);
    item.putAll(update.key());
    String expression = update.updateExpression();
    List<MatchResult> keywords = KEYWORD.matcher(expression).results()
        .toList();
    for (int index = 0; index < keywords.size(); index++) {
      MatchResult keyword = keywords.get(index);
      int end = index + 1 < keywords.size()
          ? keywords.get(index + 1).start()
          : expression.length();
      for (String change : expression.substring(keyword.end(), end)
          .split(",")) {
        apply(update, item, keyword.group(), change.trim().split("[\\s=]+"));
      }
    }
    return item;
  }

  private static void apply(Update update, Map<String, AttributeValue> item,
      String verb, String[] sides) {
    String name = update.expressionAttributeNames().getOrDefault(sides[0],
        sides[0]);
    if ("REMOVE".equals(verb)) {
      item.remove(name);
      return;
    }
    AttributeValue value = update.expressionAttributeValues().get(sides[1]);
    if ("SET".equals(verb)) {
      item.put(name, value);
      return;
    }
    long before = item.containsKey(name)
        ? Long.parseLong(item.get(name).n())
        : 0;
    item.put(name,
        AssistanceTable.number(before + Long.parseLong(value.n())));
  }
}
