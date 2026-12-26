package dev.processplatform.process.document;

import static dev.processplatform.process.document.SchemaSamples.documentWith;
import static dev.processplatform.process.document.SchemaSamples.itemWith;
import static dev.processplatform.process.document.SchemaSamples.json;
import static dev.processplatform.process.document.SchemaSamples.object;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ListField;
import dev.processplatform.process.graph.domain.model.ObjectField;

/** A estrutura com objeto e lista, no formato que o documento guarda. */
class StructureDocumentTest {

  private static final String FIRST_ITEM = "/declarations/itemDefinitions/0";
  private static final String ORDER = """
      {"$schema":"https://json-schema.org/draft/2020-12/schema",
       "type":"object","additionalProperties":false,"properties":{
        "numero":{"type":"number","title":"Número"},
        "endereco":{"type":"object","title":"Endereço","properties":{
          "rua":{"type":"string"},
          "geo":{"type":"object","additionalProperties":false,"properties":{
            "lat":{"type":"number"}}}},
         "required":["rua"]},
        "itens":{"type":"array","title":"Itens","items":{"type":"object",
          "properties":{"preco":{"type":"number","default":0},
           "entrega":{"type":"string","format":"date"}},
          "required":["preco"]}},
        "canais":{"type":"array","items":{"type":"string",
          "enum":["web","loja"]}},
        "datas":{"type":"array","items":{"type":"string","format":"date"}}},
       "required":["numero","itens"]}
      """;

  private static final List<ItemField> ORDER_FIELDS = List.of(
      ActivityField.of("numero", "Número", ActivityField.Type.NUMBER, true),
      new ObjectField("endereco", "Endereço", false, List.of(
          ActivityField.of("rua", "", ActivityField.Type.TEXT, true),
          new ObjectField("geo", "", false, List.of(ActivityField.of("lat",
              "", ActivityField.Type.NUMBER, false))))),
      new ListField("itens", "Itens", true, new ListField.ObjectItem(List.of(
          ActivityField.of("preco", "", ActivityField.Type.NUMBER, true),
          ActivityField.of("entrega", "", ActivityField.Type.DATE, false)))),
      new ListField("canais", "", false, new ListField.SimpleItem(
          ActivityField.Type.CHOICE, List.of("web", "loja"))),
      new ListField("datas", "", false, new ListField.SimpleItem(
          ActivityField.Type.DATE, List.of())));

  private static JsonNode rewritten(String before, List<ItemField> after) {
    GraphDocument document = GraphDocument.read(documentWith(json(before)));
    ItemDeclaration changed = new ItemDeclaration("pedido",
        ItemDeclaration.Kind.INFORMATION, false,
        new ItemDeclaration.Structure(after), List.of(), Map.of());
    return document
        .toJson(document.graph().withDeclarations(
            new Declarations(List.of(changed), List.of(), List.of())))
        .at("/declarations/itemDefinitions/0/structure");
  }

  @Test
  void readsObjectsAndListsInsideTheStructure() {
    assertEquals(ORDER_FIELDS, itemWith(json(ORDER)).fields());
  }

  @Test
  void writesTheSameNestedStructureBackWithoutLosingAnything() {
    ObjectNode original = documentWith(json(ORDER));
    GraphDocument document = GraphDocument.read(original);

    ObjectNode written = document.toJson(document.graph());

    assertEquals(original.at(FIRST_ITEM), written.at(FIRST_ITEM));
  }

  @Test
  void writesAStructureWithoutASourceInAFormTheReaderAccepts() {
    ItemDeclaration.Structure structure = new ItemDeclaration.Structure(
        ORDER_FIELDS);

    JsonNode written = StructureWriter.write(structure);

    assertEquals(ORDER_FIELDS, itemWith(written).fields());
  }

  @Test
  void writesAFlatStructureWithTheSameText() {
    String flat = "{\"type\":\"object\",\"properties\":{"
        + "\"motivo\":{\"type\":\"string\",\"title\":\"Motivo\"},"
        + "\"quando\":{\"type\":\"string\",\"format\":\"date\"},"
        + "\"canal\":{\"type\":\"string\",\"enum\":[\"web\",\"loja\"]}},"
        + "\"required\":[\"motivo\"]}";

    JsonNode written = rewritten(flat, itemWith(json(flat)).fields());

    assertEquals(flat, written.toString());
  }

  static Stream<Arguments> changesOfShape() {
    ActivityField text = ActivityField.of("a", "", ActivityField.Type.TEXT,
        false);
    ListField texts = new ListField("a", "", false,
        new ListField.SimpleItem(ActivityField.Type.TEXT, List.of()));
    ObjectField object = new ObjectField("a", "", false, List.of(text));
    ListField objects = new ListField("a", "", false,
        new ListField.ObjectItem(List.of(text)));
    String textSchema = "{\"type\":\"string\"}";
    String inside = object("\"b\":{\"type\":\"number\"}");
    return Stream.of(
        Arguments.of("{\"type\":\"number\",\"default\":0}", text, textSchema),
        Arguments.of(inside, text, textSchema),
        Arguments.of("{\"type\":\"array\",\"items\":" + inside + "}", text,
            textSchema),
        Arguments.of("{\"type\":\"string\",\"enum\":[\"x\"]}", object,
            object("\"a\":" + textSchema)),
        Arguments.of("{\"type\":\"string\",\"default\":\"x\"}", texts,
            "{\"type\":\"array\",\"items\":" + textSchema + "}"),
        Arguments.of("{\"type\":\"array\",\"items\":" + textSchema + "}",
            objects, "{\"type\":\"array\",\"items\":"
                + object("\"a\":" + textSchema) + "}"));
  }

  @ParameterizedTest(name = "{0} -> {2}")
  @MethodSource("changesOfShape")
  void doesNotKeepTheMembersOfTheOldType(String before, ItemField after,
      String expected) {
    JsonNode written = rewritten(object("\"a\":" + before), List.of(after));

    JsonNode field = written.at("/properties/a");
    assertEquals(List.of(after), itemWith(written).fields());
    assertEquals(json(expected), withoutDefault(field));
  }

  /** O valor padrão de um campo simples continua, como antes. */
  private static JsonNode withoutDefault(JsonNode field) {
    ObjectNode copy = field.deepCopy();
    copy.remove("default");
    return copy;
  }

  static Stream<Arguments> structuresOutOfShape() {
    String text = "{\"type\":\"string\"}";
    return Stream.of(
        Arguments.of("\"a\":{\"type\":\"object\",\"properties\":{\"b\":"
            + "{\"type\":\"integer\"}}}", "a.properties.b"),
        Arguments.of("\"a\":{\"type\":\"object\",\"required\":[\"b\"]}",
            "a.required"),
        Arguments.of(
            "\"a\":{\"type\":\"object\",\"additionalProperties\":true}",
            "a.additionalProperties"),
        Arguments.of("\"a\":{\"type\":\"object\",\"format\":\"date\"}",
            "a.format"),
        Arguments.of("\"a\":{\"type\":\"object\",\"properties\":{\" \":"
            + text + "}}", "a.properties. "),
        Arguments.of("\"a\":{\"type\":\"array\"}", "a.items"),
        Arguments.of("\"a\":{\"type\":\"array\",\"items\":" + text
            + ",\"minItems\":1}", "a.minItems"),
        Arguments.of("\"a\":{\"type\":\"array\",\"items\":"
            + "{\"type\":\"array\",\"items\":" + text + "}}", "a.items.items"),
        Arguments.of("\"a\":{\"type\":\"array\",\"items\":"
            + "{\"type\":\"string\",\"title\":\"X\"}}", "a.items.title"),
        Arguments.of("\"a\":{\"type\":\"array\",\"items\":"
            + "{\"type\":\"integer\"}}", "a.items"),
        Arguments.of("\"a\":{\"type\":\"array\",\"items\":"
            + "{\"type\":\"object\",\"title\":\"X\"}}", "a.items.title"),
        Arguments.of("\"a\":{\"type\":\"array\",\"items\":"
            + "{\"type\":\"object\",\"properties\":{\"b\":{}}}}",
            "a.items.properties.b.type"),
        Arguments.of("\"a\":{\"type\":\"string\",\"items\":" + text + "}",
            "a.items"));
  }

  @ParameterizedTest(name = "{1}")
  @MethodSource("structuresOutOfShape")
  void refusesANestedStructureOutOfShapeNamingWhereItIs(String properties,
      String path) {
    JsonNode document = documentWith(json(object(properties)));

    InvalidDocument error = assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(document));

    assertEquals("O documento do processo não tem o formato esperado em"
        + " declarations.itemDefinitions[0].structure.properties." + path
        + ".", error.getMessage());
  }
}
