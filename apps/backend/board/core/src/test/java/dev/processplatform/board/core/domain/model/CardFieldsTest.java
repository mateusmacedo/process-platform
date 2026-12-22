package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.BoardError.FieldRefusal;

class CardFieldsTest {

  private static Map<String, Object> field(Object... pairs) {
    Map<String, Object> field = new LinkedHashMap<>();
    for (int index = 0; index < pairs.length; index += 2) {
      field.put((String) pairs[index], pairs[index + 1]);
    }
    return field;
  }

  private static Map<String, Object> schema(Map<String, Object> properties,
      Object required) {
    Map<String, Object> schema = new LinkedHashMap<>();
    schema.put("type", "object");
    schema.put("properties", properties);
    if (required != null) {
      schema.put("required", required);
    }
    return schema;
  }

  private static Map<String, Object> single(String name,
      Map<String, Object> definition) {
    Map<String, Object> properties = new LinkedHashMap<>();
    properties.put(name, definition);
    return schema(properties, null);
  }

  private static List<FieldRefusal> refusals(Map<String, Object> schema) {
    BoardError error = assertThrows(BoardError.class,
        () -> CardFields.fromSchema(schema));
    assertEquals(Code.INVALID_INPUT, error.code());
    return error.fields();
  }

  private static List<String> refusedNames(Map<String, Object> schema) {
    List<String> names = new ArrayList<>();
    for (FieldRefusal refusal : refusals(schema)) {
      names.add(refusal.name());
    }
    return names;
  }

  @Test
  void readsEachKindOfFieldOfTheSlice() {
    Map<String, Object> properties = new LinkedHashMap<>();
    properties.put("invoice", field("type", "string", "title", " Nota "));
    properties.put("amount",
        field("type", "number", "title", "Valor", "default", 10.50));
    properties.put("delivery",
        field("type", "string", "format", "date", "title", "Entrega"));
    properties.put("paid",
        field("type", "boolean", "title", "Pago", "default", false));
    properties.put("urgency", field("type", "string", "title", "Urgência",
        "enum", List.of("baixa", "alta"), "default", "baixa"));

    CardFields fields = CardFields
        .fromSchema(schema(properties, List.of("invoice", "urgency")));

    assertEquals(List.of(
        new CardField("invoice", "Nota", CardFieldKind.TEXT, List.of(),
            Optional.empty(), true),
        new CardField("amount", "Valor", CardFieldKind.NUMBER, List.of(),
            Optional.of(new BigDecimal("10.5")), false),
        new CardField("delivery", "Entrega", CardFieldKind.DATE, List.of(),
            Optional.empty(), false),
        new CardField("paid", "Pago", CardFieldKind.BOOLEAN, List.of(),
            Optional.of(false), false),
        new CardField("urgency", "Urgência", CardFieldKind.OPTIONS,
            List.of("baixa", "alta"), Optional.of("baixa"), true)),
        fields.fields());
    assertEquals(List.of("invoice", "amount", "delivery", "paid", "urgency"),
        fields.names());
  }

  @Test
  void writesTheSchemaThatItReadsBack() {
    Map<String, Object> properties = new LinkedHashMap<>();
    properties.put("delivery",
        field("type", "string", "format", "date", "title", "Entrega",
            "default", "2026-12-24"));
    properties.put("urgency", field("type", "string", "title", "Urgência",
        "enum", List.of("baixa", "alta")));
    properties.put("amount", field("type", "number", "title", "Valor"));
    properties.put("paid", field("type", "boolean", "title", "Pago"));
    CardFields fields = CardFields
        .fromSchema(schema(properties, List.of("urgency")));

    Map<String, Object> written = fields.toSchema();

    assertEquals("https://json-schema.org/draft/2020-12/schema",
        written.get("$schema"));
    assertEquals("object", written.get("type"));
    assertEquals(List.of("urgency"), written.get("required"));
    assertEquals(false, written.get("additionalProperties"));
    assertEquals(field("type", "string", "title", "Entrega", "format", "date",
        "default", "2026-12-24"),
        ((Map<?, ?>) written.get("properties")).get("delivery"));
    assertEquals(fields, CardFields.fromSchema(written));
  }

  @Test
  void readsAnEmptySchemaAsNoFields() {
    CardFields fields = CardFields.fromSchema(Map.of());

    assertTrue(fields.isEmpty());
    assertEquals(CardFields.none(), fields);
    assertEquals(Optional.empty(), fields.find("amount"));
  }

  @Test
  void refusesTheRootKeywordsOutsideTheSlice() {
    Map<String, Object> schema = new LinkedHashMap<>();
    schema.put("$schema", "http://json-schema.org/draft-07/schema#");
    schema.put("type", "array");
    schema.put("additionalProperties", true);
    schema.put("$defs", Map.of());

    assertEquals(List.of("$defs", "$schema", "type", "additionalProperties"),
        refusedNames(schema));
  }

  @Test
  void refusesPropertiesThatAreNotAnObject() {
    Map<String, Object> schema = new LinkedHashMap<>();
    schema.put("properties", List.of());

    assertEquals(List.of("properties"), refusedNames(schema));
  }

  @Test
  void refusesMoreFieldsThanTheTypeHolds() {
    Map<String, Object> properties = new LinkedHashMap<>();
    for (int index = 0; index <= CardFields.MAX_FIELDS; index++) {
      properties.put("f" + index, field("type", "string", "title", "F"));
    }

    assertEquals(List.of("properties"),
        refusedNames(schema(properties, null)));
  }

  @Test
  void refusesAFieldWithAnInvalidNameOrThatIsNotAnObject() {
    Map<String, Object> properties = new LinkedHashMap<>();
    properties.put("1st", field("type", "string", "title", "Primeiro"));
    properties.put("notes", "string");

    assertEquals(List.of("properties.1st", "properties.notes"),
        refusedNames(schema(properties, null)));
  }

  @Test
  void refusesTheFieldKeywordsOutsideTheSlice() {
    assertEquals(List.of("properties.code.pattern"),
        refusedNames(single("code",
            field("type", "string", "title", "Código", "pattern", "^A"))));
  }

  @Test
  void refusesAFieldWithoutAUsableTitle() {
    assertEquals(List.of("properties.code.title"),
        refusedNames(single("code", field("type", "string"))));
    assertEquals(List.of("properties.code.title"), refusedNames(single("code",
        field("type", "string", "title", "x".repeat(81)))));
  }

  @Test
  void refusesATypeOutsideTheSlice() {
    assertEquals(List.of("properties.count.type"), refusedNames(single(
        "count", field("type", "integer", "title", "Quantidade"))));
  }

  @Test
  void refusesAFormatOtherThanADateOfAText() {
    assertEquals(List.of("properties.mail.format"), refusedNames(single(
        "mail", field("type", "string", "format", "email", "title", "E"))));
    assertEquals(List.of("properties.when.format"), refusedNames(single(
        "when", field("type", "number", "format", "date", "title", "Q"))));
    assertEquals(List.of("properties.when.format"),
        refusedNames(single("when", field("type", "string", "format", "date",
            "enum", List.of("a"), "title", "Q"))));
  }

  @Test
  void refusesOptionsThatAreNotAListOfDistinctTexts() {
    assertEquals(List.of("properties.size.enum"), refusedNames(single("size",
        field("type", "number", "enum", List.of(1), "title", "T"))));
    assertEquals(List.of("properties.size.enum"), refusedNames(single("size",
        field("type", "string", "enum", List.of(), "title", "T"))));
    assertEquals(List.of("properties.size.enum"), refusedNames(single("size",
        field("type", "string", "enum", List.of("P", "P"), "title", "T"))));
    assertEquals(List.of("properties.size.enum"), refusedNames(single("size",
        field("type", "string", "enum", List.of(" "), "title", "T"))));
    assertEquals(List.of("properties.size.enum"), refusedNames(single("size",
        field("type", "string", "enum", "P", "title", "T"))));
  }

  @Test
  void refusesADefaultThatDoesNotFitTheField() {
    assertEquals(List.of("properties.amount.default"), refusedNames(single(
        "amount", field("type", "number", "title", "V", "default", "dez"))));
    assertEquals(List.of("properties.when.default"),
        refusedNames(single("when", field("type", "string", "format", "date",
            "title", "Q", "default", "2026-02-30"))));
    assertEquals(List.of("properties.paid.default"), refusedNames(single(
        "paid", field("type", "boolean", "title", "P", "default", "sim"))));
    assertEquals(List.of("properties.size.default"),
        refusedNames(single("size", field("type", "string", "title", "T",
            "enum", List.of("P"), "default", "G"))));
    assertEquals(List.of("properties.note.default"), refusedNames(single(
        "note", field("type", "string", "title", "N", "default", ""))));
    Map<String, Object> nullDefault = field("type", "string", "title", "N");
    nullDefault.put("default", null);
    assertEquals(List.of("properties.note.default"),
        refusedNames(single("note", nullDefault)));
  }

  @Test
  void refusesARequiredListThatDoesNotNameTheFields() {
    Map<String, Object> properties = new LinkedHashMap<>();
    properties.put("note", field("type", "string", "title", "N"));

    assertEquals(List.of("required"),
        refusedNames(schema(properties, "note")));
    assertEquals(List.of("required"),
        refusedNames(schema(properties, List.of("other"))));
    assertEquals(List.of("required"),
        refusedNames(schema(properties, List.of("note", "note"))));
  }

  @Test
  void keepsTheInvariantsOfAField() {
    List<String> noOptions = List.of();
    List<String> oneOption = List.of("x");
    Optional<Object> noDefault = Optional.empty();
    Optional<Object> textDefault = Optional.of("sim");

    assertThrows(IllegalArgumentException.class, () -> new CardField("1",
        "T", CardFieldKind.TEXT, noOptions, noDefault, false));
    assertThrows(IllegalArgumentException.class, () -> new CardField("a",
        " ", CardFieldKind.TEXT, noOptions, noDefault, false));
    assertThrows(IllegalArgumentException.class, () -> new CardField("a",
        "T", CardFieldKind.OPTIONS, noOptions, noDefault, false));
    assertThrows(IllegalArgumentException.class, () -> new CardField("a",
        "T", CardFieldKind.TEXT, oneOption, noDefault, false));
    assertThrows(IllegalArgumentException.class, () -> new CardField("a",
        "T", CardFieldKind.BOOLEAN, noOptions, textDefault, false));
  }

  @Test
  void keepsTheInvariantsOfTheFields() {
    CardField note = new CardField("note", "Nota", CardFieldKind.TEXT,
        List.of(), Optional.empty(), false);
    List<CardField> repeated = List.of(note, note);
    List<CardField> many = new ArrayList<>();
    for (int index = 0; index <= CardFields.MAX_FIELDS; index++) {
      many.add(new CardField("f" + index, "F", CardFieldKind.TEXT, List.of(),
          Optional.empty(), false));
    }

    assertThrows(IllegalArgumentException.class,
        () -> new CardFields(repeated));
    assertThrows(IllegalArgumentException.class, () -> new CardFields(many));
    assertFalse(new CardFields(List.of(note)).isEmpty());
    assertEquals(Optional.of(note),
        new CardFields(List.of(note)).find("note"));
  }

  @Test
  void acceptsOnlyTheValuesThatFitEachKind() {
    assertTrue(CardField.fits(CardFieldKind.TEXT, List.of(), "a"));
    assertFalse(CardField.fits(CardFieldKind.TEXT, List.of(),
        "a".repeat(CardField.TEXT_MAX_LENGTH + 1)));
    assertFalse(CardField.fits(CardFieldKind.TEXT, List.of(), 1));
    assertTrue(CardField.fits(CardFieldKind.NUMBER, List.of(), BigDecimal.ONE));
    assertTrue(CardField.fits(CardFieldKind.DATE, List.of(), "2026-12-31"));
    assertFalse(CardField.fits(CardFieldKind.DATE, List.of(), "31/12/2026"));
    assertFalse(CardField.fits(CardFieldKind.DATE, List.of(), true));
    assertFalse(CardField.fits(CardFieldKind.OPTIONS, List.of("P"), 1));
  }
}
