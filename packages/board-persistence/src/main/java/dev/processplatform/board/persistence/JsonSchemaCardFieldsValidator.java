package dev.processplatform.board.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SchemaRegistryConfig;
import com.networknt.schema.SpecificationVersion;

import dev.processplatform.board.core.BoardError.FieldRefusal;
import dev.processplatform.board.core.domain.model.CardField;
import dev.processplatform.board.core.domain.model.CardFieldKind;
import dev.processplatform.board.core.domain.model.CardFields;
import dev.processplatform.board.core.domain.port.out.CardFieldsValidator;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * NOTE: confere os valores com o {@code networknt} da linha 2.x (ADR 0031)
 * contra o esquema de conferência que sai dos campos do tipo: o recorte do
 * ADR 0035, com {@code additionalProperties: false} e, no texto,
 * {@code minLength} 1 e {@code maxLength} de
 * {@link CardField#TEXT_MAX_LENGTH}. O {@code format: date} vale como
 * asserção, que o 2020-12 deixa desligada por padrão. As mensagens são do
 * {@code board}, em PT-BR e pelo rótulo do campo, e não as da biblioteca.
 */
@ApplicationScoped
public class JsonSchemaCardFieldsValidator implements CardFieldsValidator {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final SchemaRegistry REGISTRY = SchemaRegistry
      .withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
          builder -> builder.schemaRegistryConfig(SchemaRegistryConfig
              .builder().formatAssertionsEnabled(true).build()));
  private static final String UNKNOWN = "O tipo do cartão não tem este"
      + " campo.";
  private static final String TEXT_JSON_TYPE = "string";

  @Override
  public List<FieldRefusal> refusals(CardFields fields,
      Map<String, Object> values) {
    Schema schema = REGISTRY.getSchema(validationSchema(fields));
    List<Error> errors = schema.validate(JSON.valueToTree(values));
    Map<String, String> refused = new TreeMap<>();
    for (Error error : errors) {
      String name = fieldOf(error);
      refused.putIfAbsent(name, messageFor(error.getKeyword(),
          fields.find(name)));
    }
    List<FieldRefusal> refusals = new ArrayList<>();
    for (Map.Entry<String, String> entry : refused.entrySet()) {
      refusals.add(new FieldRefusal(entry.getKey(), entry.getValue()));
    }
    return refusals;
  }

  /**
   * O campo do erro: o que falta ({@code required}) e o que sobra
   * ({@code additionalProperties}) vêm na propriedade, apontada da raiz; os
   * outros, no primeiro passo do caminho do valor.
   */
  private static String fieldOf(Error error) {
    if (error.getInstanceLocation().getNameCount() == 0) {
      return error.getProperty();
    }
    return error.getInstanceLocation().getName(0);
  }

  private static String messageFor(String keyword,
      Optional<CardField> found) {
    if (found.isEmpty()) {
      return UNKNOWN;
    }
    CardField field = found.get();
    String subject = "O campo " + field.title();
    return switch (keyword) {
      case "required" -> "Preencha o campo " + field.title() + ".";
      case "type" -> subject + " recebe " + kindOf(field.kind()) + ".";
      case "enum" -> subject + " aceita só uma destas opções: "
          + String.join(", ", field.options()) + ".";
      case "format" -> subject + " recebe uma data no formato AAAA-MM-DD.";
      case "minLength" -> subject + " não fica vazio; para tirar o valor,"
          + " mande null.";
      case "maxLength" -> subject + " tem no máximo "
          + CardField.TEXT_MAX_LENGTH + " caracteres.";
      default -> "O valor não serve ao campo " + field.title() + ".";
    };
  }

  private static String kindOf(CardFieldKind kind) {
    return switch (kind) {
      case NUMBER -> "um número";
      case BOOLEAN -> "sim ou não (true ou false)";
      case TEXT, DATE, OPTIONS -> "um texto";
    };
  }

  private static JsonNode validationSchema(CardFields fields) {
    ObjectNode schema = JSON.createObjectNode();
    schema.put("type", "object");
    ObjectNode properties = schema.putObject("properties");
    ArrayNode required = schema.putArray("required");
    for (CardField field : fields.fields()) {
      properties.set(field.name(), property(field));
      if (field.required()) {
        required.add(field.name());
      }
    }
    schema.put("additionalProperties", false);
    return schema;
  }

  private static ObjectNode property(CardField field) {
    ObjectNode property = JSON.createObjectNode();
    switch (field.kind()) {
      case TEXT -> {
        property.put("type", TEXT_JSON_TYPE);
        property.put("minLength", 1);
        property.put("maxLength", CardField.TEXT_MAX_LENGTH);
      }
      case NUMBER -> property.put("type", "number");
      case DATE -> {
        property.put("type", TEXT_JSON_TYPE);
        property.put("format", "date");
      }
      case BOOLEAN -> property.put("type", "boolean");
      case OPTIONS -> {
        property.put("type", TEXT_JSON_TYPE);
        ArrayNode options = property.putArray("enum");
        field.options().forEach(options::add);
      }
    }
    return property;
  }
}
