package dev.processplatform.process.adapters.out.contract;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;

/**
 * Um esquema com o que ele junta de outros lugares do documento: ele mesmo, o
 * alvo do {@code $ref} e as partes do {@code allOf}, na ordem em que valem.
 *
 * <p>
 * NOTE: é a mesma ordem do conversor de JSON Schema, que faz a conversão de
 * fato. Aqui só se olha o primeiro nível, para dar lugar a cada campo da
 * chamada antes de converter.
 */
final class SchemaParts {

  static final String REF = "$ref";
  static final String PROPERTIES = "properties";
  static final String REQUIRED = "required";
  private static final String ALL_OF = "allOf";
  private static final String ITEMS = "items";

  /** WHY: os mesmos tetos do conversor, para o arquivo que se multiplica. */
  private static final int MAX_MEMBERS = 10_000;
  private static final int MAX_NESTING = 100;

  /** O que não muda os campos: nada disso vira aviso. */
  private static final Set<String> SILENT = Set.of(REF, ALL_OF, PROPERTIES,
      REQUIRED, "type", "title", "description", "$schema", "$id", "$defs",
      "$comment", "definitions", "xml", "externalDocs");

  private final JsonNode document;
  private final List<JsonNode> parts = new ArrayList<>();
  private final Set<String> followed = new HashSet<>();
  private int members;

  private SchemaParts(JsonNode document) {
    this.document = document;
  }

  static SchemaParts of(JsonNode schema, JsonNode document) {
    SchemaParts found = new SchemaParts(document);
    found.collect(schema, 0);
    return found;
  }

  private void collect(JsonNode schema, int nesting) {
    count(schema, nesting);
    parts.add(schema);
    JsonNode reference = schema.path(REF);
    if (reference.isTextual() && followed.add(reference.textValue())) {
      collect(targetOf(reference.textValue()), nesting + 1);
    }
    for (JsonNode part : schema.path(ALL_OF)) {
      collect(part, nesting + 1);
    }
  }

  private void count(JsonNode schema, int nesting) {
    members += 1 + schema.size() + schema.path(PROPERTIES).size();
    if (members > MAX_MEMBERS || nesting > MAX_NESTING) {
      throw new OperationRefused(
          "A estrutura abre em campos demais quando as referências são"
              + " seguidas.");
    }
  }

  private JsonNode targetOf(String reference) {
    return isLocal(reference)
        ? document.at(pointerOf(reference))
        : MissingNode.getInstance();
  }

  /** Verdadeiro na referência para dentro do próprio documento. */
  static boolean isLocal(String reference) {
    return reference.startsWith("#/");
  }

  /** NOTE: o que vem depois do {@code #} pode trazer {@code %20} de URI. */
  static String pointerOf(String reference) {
    try {
      return new URI(reference).getFragment();
    } catch (URISyntaxException unescaped) {
      return reference.substring(1);
    }
  }

  /** As propriedades na ordem do arquivo; a primeira de cada nome vale. */
  Map<String, JsonNode> declaredFields() {
    Map<String, JsonNode> found = new LinkedHashMap<>();
    for (JsonNode part : parts) {
      part.path(PROPERTIES).properties().forEach(property -> found
          .putIfAbsent(property.getKey(), property.getValue()));
    }
    return found;
  }

  Set<String> requiredFields() {
    Set<String> found = new LinkedHashSet<>();
    for (JsonNode part : parts) {
      part.path(REQUIRED).forEach(name -> found.add(name.asText()));
    }
    return found;
  }

  /** O esquema dos itens, na lista. */
  Optional<JsonNode> items() {
    return parts.stream().map(part -> part.path(ITEMS))
        .filter(JsonNode::isObject).findFirst();
  }

  /** As regras do esquema que não cabem na lista de campos dele. */
  Set<String> otherKeywords() {
    Set<String> found = new LinkedHashSet<>();
    for (JsonNode part : parts) {
      part.fieldNames().forEachRemaining(found::add);
    }
    found.removeIf(
        keyword -> SILENT.contains(keyword) || keyword.startsWith("x-"));
    return found;
  }
}
