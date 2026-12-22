package dev.processplatform.process.adapters.out.persistence;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Update;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

/**
 * Uma atualização condicional de um item: o que muda, o que sai e as
 * condições, com cada atributo por apelido (evita as palavras reservadas do
 * DynamoDB).
 */
final class Changes {

  private final List<String> sets = new ArrayList<>();
  private final List<String> removes = new ArrayList<>();
  private final List<String> conditions = new ArrayList<>();
  private final Map<String, String> names = new HashMap<>();
  private final Map<String, AttributeValue> values = new HashMap<>();

  Changes set(String attribute, AttributeValue value) {
    names.put("#" + attribute, attribute);
    values.put(":" + attribute, value);
    sets.add("#" + attribute + " = :" + attribute);
    return this;
  }

  Changes remove(String attribute) {
    names.put("#" + attribute, attribute);
    removes.add("#" + attribute);
    return this;
  }

  /** Só atualiza se o atributo ainda valer {@code expected}. */
  Changes require(String attribute, AttributeValue expected) {
    names.put("#" + attribute, attribute);
    values.put(":was_" + attribute, expected);
    conditions.add("#" + attribute + " = :was_" + attribute);
    return this;
  }

  Changes requireExisting() {
    conditions.add("attribute_exists(pk)");
    return this;
  }

  Update toUpdate(String table, Map<String, AttributeValue> key) {
    return Update.builder().tableName(table).key(key)
        .updateExpression(expression())
        .conditionExpression(String.join(" AND ", conditions))
        .expressionAttributeNames(names).expressionAttributeValues(values)
        .build();
  }

  UpdateItemRequest toRequest(String table, Map<String, AttributeValue> key) {
    Update update = toUpdate(table, key);
    return UpdateItemRequest.builder().tableName(table).key(key)
        .updateExpression(update.updateExpression())
        .conditionExpression(update.conditionExpression())
        .expressionAttributeNames(names).expressionAttributeValues(values)
        .build();
  }

  private String expression() {
    String text = "SET " + String.join(", ", sets);
    if (removes.isEmpty()) {
      return text;
    }
    return text + " REMOVE " + String.join(", ", removes);
  }
}
