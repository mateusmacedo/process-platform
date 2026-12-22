package dev.processplatform.board.core.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.FieldRefusal;

/**
 * Lê e escreve o recorte de JSON Schema 2020-12 dos campos de um tipo de
 * cartão (ADR 0035).
 *
 * <p>
 * NOTE: na raiz, o recorte aceita {@code $schema} (só o 2020-12),
 * {@code type: object}, {@code properties}, {@code required} e
 * {@code additionalProperties: false}; em cada campo, {@code type},
 * {@code title}, {@code format: date}, {@code enum} e {@code default}. Cada
 * uma das demais palavras-chave fica fora. A escrita sai com
 * {@code $schema}, {@code type} e {@code additionalProperties: false}, que a
 * leitura aceita de volta.
 */
final class CardFieldsSchema {

  static final String DIALECT = "https://json-schema.org/draft/2020-12/schema";
  private static final String SCHEMA_KEYWORD = "$schema";
  private static final String TYPE_KEYWORD = "type";
  private static final String PROPERTIES_KEYWORD = "properties";
  private static final String REQUIRED_KEYWORD = "required";
  private static final String ADDITIONAL_PROPERTIES_KEYWORD = "additionalProperties";
  private static final String TITLE_KEYWORD = "title";
  private static final String FORMAT_KEYWORD = "format";
  private static final String ENUM_KEYWORD = "enum";
  private static final String DEFAULT_KEYWORD = "default";
  private static final Set<String> ROOT_KEYWORDS = Set.of(SCHEMA_KEYWORD,
      TYPE_KEYWORD, PROPERTIES_KEYWORD, REQUIRED_KEYWORD,
      ADDITIONAL_PROPERTIES_KEYWORD);
  private static final Set<String> FIELD_KEYWORDS = Set.of(TYPE_KEYWORD,
      TITLE_KEYWORD, FORMAT_KEYWORD, ENUM_KEYWORD, DEFAULT_KEYWORD);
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
    schema.put(SCHEMA_KEYWORD, DIALECT);
    schema.put(TYPE_KEYWORD, "object");
    schema.put(PROPERTIES_KEYWORD, properties);
    schema.put(REQUIRED_KEYWORD, required);
    schema.put(ADDITIONAL_PROPERTIES_KEYWORD, false);
    return schema;
  }

  private static Map<String, Object> property(CardField field) {
    Map<String, Object> property = new LinkedHashMap<>();
    property.put(TYPE_KEYWORD, typeOf(field.kind()));
    property.put(TITLE_KEYWORD, field.title());
    if (field.kind() == CardFieldKind.DATE) {
      property.put(FORMAT_KEYWORD, DATE_FORMAT);
    }
    if (field.kind() == CardFieldKind.OPTIONS) {
      property.put(ENUM_KEYWORD, field.options());
    }
    field.defaultValue()
        .ifPresent(value -> property.put(DEFAULT_KEYWORD, value));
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
      expect(schema, SCHEMA_KEYWORD, DIALECT,
          "Só o JSON Schema 2020-12 é aceito: " + DIALECT + ".");
      expect(schema, TYPE_KEYWORD, "object",
          "Os campos formam um objeto: type é object.");
      expect(schema, ADDITIONAL_PROPERTIES_KEYWORD, Boolean.FALSE,
          "Só additionalProperties: false é aceito.");
      Map<String, Object> properties = properties(
          schema.get(PROPERTIES_KEYWORD));
      Set<String> required = required(schema.get(REQUIRED_KEYWORD),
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
        refuse(PROPERTIES_KEYWORD, "properties é um objeto com os campos.");
        return properties;
      }
      for (Map.Entry<?, ?> entry : found.entrySet()) {
        properties.put(String.valueOf(entry.getKey()), entry.getValue());
      }
      if (properties.size() > CardFields.MAX_FIELDS) {
        refuse(PROPERTIES_KEYWORD, "O tipo de cartão tem no máximo "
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
        refuse(REQUIRED_KEYWORD,
            "required é uma lista com nomes de properties.");
        return required;
      }
      for (Object name : listed) {
        boolean known = name instanceof String text && names.contains(text);
        if (!known || !required.add((String) name)) {
          refuse(REQUIRED_KEYWORD, "required lista só nomes de properties, sem"
              + " repetir: " + name + ".");
        }
      }
      return required;
    }

    private Optional<CardField> field(String name, Object value,
        boolean required) {
      String path = "properties." + name;
      if (!CardField.NAME_FORMAT.matcher(name).matches()) {
        refuse(path, "O nome do campo começa por letra e tem só letras,"
            + " números e _, " + upToCharacters(CardField.NAME_MAX_LENGTH));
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
      String title = title(path, definition.get(TITLE_KEYWORD));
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
            + " com " + upToCharacters(CardField.TITLE_MAX_LENGTH));
      }
      return title;
    }

    private Optional<CardFieldKind> kind(String path, Map<?, ?> definition) {
      Object type = definition.get(TYPE_KEYWORD);
      boolean hasFormat = definition.containsKey(FORMAT_KEYWORD);
      boolean hasEnum = definition.containsKey(ENUM_KEYWORD);
      if (hasFormat && (!TEXT.equals(type) || hasEnum
          || !DATE_FORMAT.equals(definition.get(FORMAT_KEYWORD)))) {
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
      boolean textWithOptions = definition.containsKey(ENUM_KEYWORD)
          && TEXT.equals(definition.get(TYPE_KEYWORD));
      if (!textWithOptions) {
        return List.of();
      }
      List<String> options = new ArrayList<>();
      Object value = definition.get(ENUM_KEYWORD);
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
            + " opções de texto diferentes, de "
            + upToCharacters(CardField.OPTION_MAX_LENGTH));
        return List.of();
      }
      return options;
    }

    private static boolean isOption(Object option) {
      return option instanceof String text && !text.isBlank()
          && text.length() <= CardField.OPTION_MAX_LENGTH;
    }

    private static String upToCharacters(int max) {
      return "até " + max + " caracteres.";
    }

    private Optional<Object> defaultValue(String path, Map<?, ?> definition,
        CardFieldKind kind, List<String> options) {
      if (!definition.containsKey(DEFAULT_KEYWORD)) {
        return Optional.empty();
      }
      Object value = definition.get(DEFAULT_KEYWORD);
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
