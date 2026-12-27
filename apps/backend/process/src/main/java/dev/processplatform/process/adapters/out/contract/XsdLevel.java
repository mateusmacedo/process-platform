package dev.processplatform.process.adapters.out.contract;

import java.util.HashSet;
import java.util.Set;

import javax.xml.namespace.QName;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Os campos de um elemento que tem outros dentro, no esquema que o conversor
 * lê, com o nome que cada um ganha no processo.
 */
final class XsdLevel {

  private final String path;
  private final ContractNames names = new ContractNames();
  private final Set<QName> elements = new HashSet<>();
  private final ObjectNode schema = JsonNodeFactory.instance.objectNode();

  /** {@code path} é o do elemento de fora; vazio no corpo do envelope. */
  XsdLevel(String path) {
    this.path = path;
    schema.put("type", "object");
    schema.putObject(SchemaParts.PROPERTIES);
    schema.putArray(SchemaParts.REQUIRED);
  }

  /** Falso no elemento que este nível já tem. */
  boolean accepts(QName element) {
    return elements.add(element);
  }

  String nameFor(QName element) {
    return names.field(element.getLocalPart());
  }

  String path() {
    return path;
  }

  String pathOf(String field) {
    return path.isEmpty() ? field : path + "." + field;
  }

  void add(String field, JsonNode described, boolean required) {
    schema.withObjectProperty(SchemaParts.PROPERTIES).set(field, described);
    if (required) {
      schema.withArray(SchemaParts.REQUIRED).add(field);
    }
  }

  ObjectNode schema() {
    return schema;
  }
}
