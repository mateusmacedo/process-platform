package dev.playground.board.core.domain.model;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.BoardError.FieldRefusal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Lê e escreve o recorte de JSON Schema 2020-12 dos campos de um tipo de
 * cartão (ADR 0035).
 *
 * <p>
 * NOTE: na raiz, o recorte aceita {@code $schema} (só o 2020-12),
 * {@code type: object}, {@code properties}, {@code required} e
 * {@code additionalProperties: false}; em cada campo, {@code type},
 * {@code title}, {@code format: date}, {@code enum} e {@code default}. Todo o
 * resto fica fora. A escrita sai com {@code $schema}, {@code type} e
 * {@code additionalProperties: false}, que a leitura aceita de volta.
 */
final class CardFieldsSchema {

  static final String DIALECT = "https://json-schema.org/draft/2020-12/schema";
  private static final Set<String> ROOT_KEYWORDS = Set.of("$schema", "type",
      "properties", "required", "additionalProperties");
  private static final Set<String> FIELD_KEYWORDS = Set.of("type", "title",
      "format", "enum", "default");
  private static final String OUTSIDE = "Palavra-chave fora do recorte dos"
      + " campos do tipo de cartão.";
  private static final String TEXT = "string";
  private static final String NUMBER = "number";
  private static final String BOOLEAN = "boolean";
  private static final String DATE_FORMAT = "date";

  private CardFieldsSchema() {
  }

  static CardFields read(Map<String, Object> schema) {
    Reading reading = new Reading();
    CardFields fields = reading.root(schema);
    if (!reading.refusals.isEmpty()) {
      throw BoardError.invalidInput(
          "O esquema dos campos sai do recorte aceito.", reading.refusals);
    }
    return fields;
  }

  static Map<String, Object> write(CardFields fields) {
    Map<String, Object> properties = new LinkedHashMap<>();
    List<String> required = new ArrayList<>();
    for (CardField field : fields.fields()) {
      properties.put(field.name(), property(field));
      if (field.required()) {
        required.add(field.name());
      }
    }
    Map<String, Object> schema = new LinkedHashMap<>();
    schema.put("$schema", DIALECT);
    schema.put("type", "object");
    schema.put("properties", properties);
    schema.put("required", required);
    schema.put("additionalProperties", false);
    return schema;
  }

  private static Map<String, Object> property(CardField field) {
    Map<String, Object> property = new LinkedHashMap<>();
    property.put("type", typeOf(field.kind()));
    property.put("title", field.title());
    if (field.kind() == CardFieldKind.DATE) {
      property.put("format", DATE_FORMAT);
    }
    if (field.kind() == CardFieldKind.OPTIONS) {
      property.put("enum", field.options());
    }
    field.defaultValue().ifPresent(value -> property.put("default", value));
    return property;
  }

  private static String typeOf(CardFieldKind kind) {
    return switch (kind) {
      case TEXT, DATE, OPTIONS -> TEXT;
      case NUMBER -> NUMBER;
      case BOOLEAN -> BOOLEAN;
    };
  }

  /** Uma leitura do esquema, que junta tudo o que está fora do recorte. */
  private static final class Reading {

    private final List<FieldRefusal> refusals = new ArrayList<>();

    CardFields root(Map<String, Object> schema) {
      for (String keyword : schema.keySet()) {
        if (!ROOT_KEYWORDS.contains(keyword)) {
          refuse(keyword, OUTSIDE);
        }
      }
      expect(schema, "$schema", DIALECT,
          "Só o JSON Schema 2020-12 é aceito: " + DIALECT + ".");
      expect(schema, "type", "object",
          "Os campos formam um objeto: type é object.");
      expect(schema, "additionalProperties", Boolean.FALSE,
          "Só additionalProperties: false é aceito.");
      Map<String, Object> properties = properties(schema.get("properties"));
      Set<String> required = required(schema.get("required"),
          properties.keySet());
      List<CardField> fields = new ArrayList<>();
      for (Map.Entry<String, Object> entry : properties.entrySet()) {
        boolean isRequired = required.contains(entry.getKey());
        field(entry.getKey(), entry.getValue(), isRequired)
            .ifPresent(fields::add);
      }
      if (!refusals.isEmpty()) {
        return CardFields.none();
      }
      return new CardFields(fields);
    }

    private void expect(Map<String, Object> schema, String keyword,
        Object accepted, String message) {
      if (schema.containsKey(keyword)
          && !accepted.equals(schema.get(keyword))) {
        refuse(keyword, message);
      }
    }

    private Map<String, Object> properties(Object value) {
      Map<String, Object> properties = new LinkedHashMap<>();
      if (value == null) {
        return properties;
      }
      if (!(value instanceof Map<?, ?> found)) {
        refuse("properties", "properties é um objeto com os campos.");
        return properties;
      }
      for (Map.Entry<?, ?> entry : found.entrySet()) {
        properties.put(String.valueOf(entry.getKey()), entry.getValue());
      }
      if (properties.size() > CardFields.MAX_FIELDS) {
        refuse("properties", "O tipo de cartão tem no máximo "
            + CardFields.MAX_FIELDS + " campos.");
      }
      return properties;
    }

    private Set<String> required(Object value, Set<String> names) {
      Set<String> required = new HashSet<>();
      if (value == null) {
        return required;
      }
      if (!(value instanceof List<?> listed)) {
        refuse("required", "required é uma lista com nomes de properties.");
        return required;
      }
      for (Object name : listed) {
        boolean known = name instanceof String text && names.contains(text);
        if (!known || !required.add((String) name)) {
          refuse("required", "required lista só nomes de properties, sem"
              + " repetir: " + name + ".");
        }
      }
      return required;
    }

    private Optional<CardField> field(String name, Object value,
        boolean required) {
      String path = "properties." + name;
      if (!CardField.NAME.matcher(name).matches()) {
        refuse(path, "O nome do campo começa por letra e tem só letras,"
            + " números e _, até " + CardField.NAME_MAX_LENGTH
            + " caracteres.");
        return Optional.empty();
      }
      if (!(value instanceof Map<?, ?> definition)) {
        refuse(path, "Cada campo é um objeto com type e title.");
        return Optional.empty();
      }
      int before = refusals.size();
      for (Object keyword : definition.keySet()) {
        if (!FIELD_KEYWORDS.contains(String.valueOf(keyword))) {
          refuse(path + "." + keyword, OUTSIDE);
        }
      }
      String title = title(path, definition.get("title"));
      Optional<CardFieldKind> kind = kind(path, definition);
      List<String> options = options(path, definition);
      Optional<Object> defaultValue = kind.flatMap(
          found -> defaultValue(path, definition, found, options));
      if (refusals.size() > before) {
        return Optional.empty();
      }
      return Optional.of(new CardField(name, title, kind.orElseThrow(),
          options, defaultValue, required));
    }

    private String title(String path, Object value) {
      String title = value instanceof String text ? text.strip() : "";
      if (title.isEmpty() || title.length() > CardField.TITLE_MAX_LENGTH) {
        refuse(path + ".title", "O campo precisa de title, o rótulo da tela,"
            + " com até " + CardField.TITLE_MAX_LENGTH + " caracteres.");
      }
      return title;
    }

    private Optional<CardFieldKind> kind(String path, Map<?, ?> definition) {
      Object type = definition.get("type");
      boolean hasFormat = definition.containsKey("format");
      boolean hasEnum = definition.containsKey("enum");
      if (hasFormat && (!TEXT.equals(type) || hasEnum
          || !DATE_FORMAT.equals(definition.get("format")))) {
        refuse(path + ".format", "Só format: date, num campo string sem"
            + " enum.");
      }
      if (hasEnum && !TEXT.equals(type)) {
        refuse(path + ".enum", "A lista de opções (enum) é de um campo"
            + " string.");
      }
      if (TEXT.equals(type)) {
        return Optional.of(textKind(hasFormat, hasEnum));
      }
      if (NUMBER.equals(type)) {
        return Optional.of(CardFieldKind.NUMBER);
      }
      if (BOOLEAN.equals(type)) {
        return Optional.of(CardFieldKind.BOOLEAN);
      }
      refuse(path + ".type", "O tipo do campo é string, number ou boolean.");
      return Optional.empty();
    }

    private static CardFieldKind textKind(boolean hasFormat,
        boolean hasEnum) {
      if (hasEnum) {
        return CardFieldKind.OPTIONS;
      }
      if (hasFormat) {
        return CardFieldKind.DATE;
      }
      return CardFieldKind.TEXT;
    }

    private List<String> options(String path, Map<?, ?> definition) {
      boolean textWithOptions = definition.containsKey("enum")
          && TEXT.equals(definition.get("type"));
      if (!textWithOptions) {
        return List.of();
      }
      List<String> options = new ArrayList<>();
      Object value = definition.get("enum");
      boolean valid = value instanceof List<?> listed && !listed.isEmpty()
          && listed.size() <= CardField.OPTIONS_MAX;
      if (valid) {
        for (Object option : (List<?>) value) {
          valid = valid && isOption(option) && !options.contains(option);
          options.add(String.valueOf(option));
        }
      }
      if (!valid) {
        refuse(path + ".enum", "enum lista de 1 a " + CardField.OPTIONS_MAX
            + " opções de texto diferentes, de até "
            + CardField.OPTION_MAX_LENGTH + " caracteres.");
        return List.of();
      }
      return options;
    }

    private static boolean isOption(Object option) {
      return option instanceof String text && !text.isBlank()
          && text.length() <= CardField.OPTION_MAX_LENGTH;
    }

    private Optional<Object> defaultValue(String path, Map<?, ?> definition,
        CardFieldKind kind, List<String> options) {
      if (!definition.containsKey("default")) {
        return Optional.empty();
      }
      Object value = definition.get("default");
      boolean fits = FieldValue.isSimple(value) && CardField.fits(kind,
          options, FieldValue.normalized(value));
      if (!fits) {
        refuse(path + ".default",
            "O valor inicial (default) não serve ao tipo do campo.");
        return Optional.empty();
      }
      return Optional.of(value);
    }

    private void refuse(String name, String message) {
      refusals.add(new FieldRefusal(name, message));
    }
  }
}
