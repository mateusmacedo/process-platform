package dev.processplatform.process.adapters.out.persistence;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/** Leitura e escrita dos atributos tipados dos itens da tabela. */
final class Attributes {

  private Attributes() {
  }

  static AttributeValue text(String value) {
    return AttributeValue.fromS(value);
  }

  static AttributeValue number(long value) {
    return AttributeValue.fromN(Long.toString(value));
  }

  static AttributeValue flag(boolean value) {
    return AttributeValue.fromBool(value);
  }

  static AttributeValue instant(Instant value) {
    return AttributeValue.fromS(value.toString());
  }

  /** A lista de textos, na ordem dada. */
  static AttributeValue texts(List<String> values) {
    List<AttributeValue> items = new ArrayList<>();
    for (String value : values) {
      items.add(AttributeValue.fromS(value));
    }
    return AttributeValue.fromL(items);
  }

  static String text(Map<String, AttributeValue> item, String name) {
    return item.get(name).s();
  }

  /** O texto do atributo, ou {@code null} quando o item não o tem. */
  static String optionalText(Map<String, AttributeValue> item, String name) {
    AttributeValue value = item.get(name);
    return value == null ? null : value.s();
  }

  static long number(Map<String, AttributeValue> item, String name) {
    return Long.parseLong(item.get(name).n());
  }

  /** O número do atributo, ou {@code null} quando o item não o tem. */
  static Long optionalNumber(Map<String, AttributeValue> item, String name) {
    AttributeValue value = item.get(name);
    return value == null ? null : Long.valueOf(value.n());
  }

  /** Os textos da lista, vazia quando o item não a tem. */
  static List<String> texts(Map<String, AttributeValue> item, String name) {
    AttributeValue value = item.get(name);
    if (value == null) {
      return List.of();
    }
    List<String> texts = new ArrayList<>();
    for (AttributeValue element : value.l()) {
      texts.add(element.s());
    }
    return texts;
  }

  static boolean flag(Map<String, AttributeValue> item, String name) {
    return item.get(name).bool();
  }

  static Instant instant(Map<String, AttributeValue> item, String name) {
    return Instant.parse(item.get(name).s());
  }
}
