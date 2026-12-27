package dev.processplatform.process.adapters.out.contract;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.document.JsonSchemaConverter;
import dev.processplatform.process.graph.domain.model.HttpBinding;
import dev.processplatform.process.graph.domain.model.SchemaConversion;
import dev.processplatform.process.graph.domain.model.StructureLimits;

/**
 * Os campos de uma mensagem da chamada, vindos de lugares diferentes do
 * arquivo (parâmetros e corpo), reunidos num esquema só para o conversor.
 */
final class CallFields {

  /** O nome no serviço do campo que é o corpo inteiro. */
  static final String WHOLE_BODY = "";

  /**
   * Um campo antes de converter: o nome no processo, o lugar e o nome no
   * serviço. Com {@code repeats}, uma lista vai com o nome repetido.
   */
  record Slot(String field, HttpBinding.Place place, String name,
      boolean required, JsonNode schema, boolean repeats) {

    boolean isRenamed() {
      return !name.equals(WHOLE_BODY) && !name.equals(field);
    }
  }

  private final JsonNode document;
  private final ContractNames names = new ContractNames();
  private final List<Slot> slots = new ArrayList<>();
  private final Set<String> undescribed = new LinkedHashSet<>();
  private final Set<String> otherKeywords = new LinkedHashSet<>();

  CallFields(JsonNode document) {
    this.document = document;
  }

  void add(ServiceOperation.Parameter parameter) {
    slots.add(new Slot(names.field(parameter.name()), parameter.place(),
        parameter.name(), parameter.required(), parameter.schema(),
        parameter.repeats()));
  }

  /**
   * Cada propriedade do corpo vira um campo; o corpo que não é um objeto com
   * propriedades vira um campo só, chamado {@code wholeName}.
   */
  void addBody(ServiceOperation.Payload body, String wholeName) {
    SchemaParts parts = SchemaParts.of(body.schema(), document);
    Map<String, JsonNode> properties = parts.declaredFields();
    if (properties.isEmpty()) {
      requireNoForm(body);
      slots.add(new Slot(names.field(wholeName), HttpBinding.Place.BODY,
          WHOLE_BODY, body.required(), body.schema(), false));
      return;
    }
    Set<String> required = parts.requiredFields();
    properties.forEach((name, schema) -> slots
        .add(new Slot(names.field(name), HttpBinding.Place.BODY, name,
            required.contains(name), schema,
            body.isForm() && !body.joined().contains(name))));
    required.stream().filter(name -> !properties.containsKey(name))
        .forEach(undescribed::add);
    otherKeywords.addAll(parts.otherKeywords());
  }

  /** WHY: no formulário cada valor tem nome; não há corpo de um campo só. */
  private static void requireNoForm(ServiceOperation.Payload body) {
    if (body.isForm()) {
      throw new OperationRefused(
          "O formulário do pedido não descreve os campos dele.");
    }
  }

  boolean isEmpty() {
    return slots.isEmpty();
  }

  /** As regras do corpo que não cabem numa lista de campos. */
  Set<String> otherKeywords() {
    return otherKeywords;
  }

  /**
   * WHY: a estrutura guarda um número limitado de campos; quando há mais do
   * que isso, os obrigatórios entram primeiro, porque sem um deles a chamada
   * nunca daria certo.
   */
  List<Slot> slots() {
    if (slots.size() <= StructureLimits.MAX_FIELDS) {
      return List.copyOf(slots);
    }
    return slots.stream()
        .sorted(Comparator.comparing(Slot::required).reversed())
        .toList();
  }

  SchemaConversion convert() {
    ObjectNode schema = JsonNodeFactory.instance.objectNode();
    schema.put("type", "object");
    ObjectNode properties = schema.putObject(SchemaParts.PROPERTIES);
    ArrayNode required = schema.putArray(SchemaParts.REQUIRED);
    for (Slot slot : slots()) {
      properties.set(slot.field(), slot.schema());
      if (slot.required()) {
        required.add(slot.field());
      }
    }
    undescribed.forEach(required::add);
    return JsonSchemaConverter.convert(schema, document);
  }
}
