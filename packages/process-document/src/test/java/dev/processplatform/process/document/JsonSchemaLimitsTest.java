package dev.processplatform.process.document;

import static dev.processplatform.process.document.SchemaSamples.messageOf;
import static dev.processplatform.process.document.SchemaSamples.object;
import static dev.processplatform.process.document.SchemaSamples.omitted;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ObjectField;
import dev.processplatform.process.graph.domain.model.SchemaConversion;

/** As referências em ciclo, os limites e o arquivo que não dá para ler. */
class JsonSchemaLimitsTest {

  private static final String TEXT = "{\"type\":\"string\"}";
  private static final String TOO_MANY_PARTS = "O esquema abre em partes"
      + " demais quando as referências são seguidas. Traga um esquema menor.";

  private static InvalidSchema refusalOf(String text) {
    return assertThrows(InvalidSchema.class,
        () -> JsonSchemaConverter.convert(text));
  }

  /** Propriedades de texto {@code c0}, {@code c1} e assim por diante. */
  private static String texts(int count) {
    StringBuilder properties = new StringBuilder();
    for (int index = 0; index < count; index++) {
      properties.append(index == 0 ? "" : ",").append("\"c").append(index)
          .append("\":").append(TEXT);
    }
    return properties.toString();
  }

  private static List<String> namesAt(SchemaConversion conversion,
      String field, int depth) {
    List<? extends ItemField> fields = conversion.structure().fields();
    for (int level = 0; level < depth; level++) {
      fields = fields.stream().filter(inner -> inner.name().equals(field))
          .map(ObjectField.class::cast).findFirst().orElseThrow().fields();
    }
    return fields.stream().map(ItemField::name).toList();
  }

  @Test
  void stopsACycleOfReferencesAtTheDepthLimit() {
    SchemaConversion conversion = JsonSchemaConverter.convert("""
        {"$ref":"#/$defs/Pessoa","$defs":{"Pessoa":{"type":"object",
          "properties":{"nome":{"type":"string"},
           "chefe":{"$ref":"#/$defs/Pessoa"}}}}}
        """);

    assertEquals(List.of("nome", "chefe"), namesAt(conversion, "chefe", 3));
    assertEquals(List.of("nome"), namesAt(conversion, "chefe", 4));
    assertEquals(
        List.of("circular-reference chefe.chefe.chefe.chefe.chefe"),
        omitted(conversion));
    assertEquals("O campo \"chefe.chefe.chefe.chefe.chefe\" refere"
        + " \"#/$defs/Pessoa\", que volta a si mesma, e a repetição ficou de"
        + " fora.", messageOf(conversion, "circular-reference"));
  }

  @Test
  void stopsASchemaThatRefersToItsOwnRoot() {
    SchemaConversion conversion = JsonSchemaConverter.convert(object(
        "\"nome\":" + TEXT + ",\"filho\":{\"$ref\":\"#\"}"));

    assertEquals(
        List.of("circular-reference filho.filho.filho.filho.filho"),
        omitted(conversion));
  }

  @Test
  void leavesOutAReferenceThatOnlyPointsToItself() {
    SchemaConversion conversion = JsonSchemaConverter.convert("""
        {"properties":{"a":{"$ref":"#/$defs/A"},"b":{"type":"string"}},
         "$defs":{"A":{"$ref":"#/$defs/B"},"B":{"$ref":"#/$defs/A"}}}
        """);

    assertEquals(List.of("b"), namesAt(conversion, "", 0));
    assertEquals(List.of("circular-reference a"), omitted(conversion));
  }

  @Test
  void leavesOutTheObjectBeyondTheDepthLimit() {
    String schema = TEXT;
    for (int level = 0; level < 6; level++) {
      schema = object("\"n\":" + schema + ",\"t\":" + TEXT);
    }

    SchemaConversion conversion = JsonSchemaConverter.convert(schema);

    assertEquals(List.of("t"), namesAt(conversion, "n", 4));
    assertEquals(List.of("depth-limit n.n.n.n.n"), omitted(conversion));
    assertEquals("O campo \"n.n.n.n.n\" passa de 5 níveis de campos e ficou"
        + " de fora.", messageOf(conversion, "depth-limit"));
  }

  @Test
  void leavesOutTheFieldsBeyondTheLimitOfAnObject() {
    SchemaConversion conversion = JsonSchemaConverter
        .convert(object(texts(32)));

    assertEquals(30, conversion.structure().fields().size());
    assertEquals(List.of("field-limit c30", "field-limit c31"),
        omitted(conversion));
    assertEquals("O campo \"c30\" ficou de fora: um objeto tem até 30 campos,"
        + " e a estrutura inteira, até 200.",
        messageOf(conversion, "field-limit"));
  }

  @Test
  void leavesOutTheFieldsBeyondTheLimitOfTheWholeStructure() {
    StringBuilder objects = new StringBuilder();
    for (int index = 0; index < 7; index++) {
      objects.append(index == 0 ? "" : ",").append("\"o").append(index)
          .append("\":").append(object(texts(30)));
    }

    SchemaConversion conversion = JsonSchemaConverter
        .convert(object(objects.toString()));

    assertEquals(30, namesAt(conversion, "o5", 1).size());
    assertEquals(13, namesAt(conversion, "o6", 1).size());
    assertEquals(17, conversion.omissions().size());
    assertEquals("field-limit o6.c13", omitted(conversion).get(0));
  }

  @Test
  void refusesReferencesThatOpenInTooManyParts() {
    StringBuilder definitions = new StringBuilder();
    for (int index = 0; index < 20; index++) {
      String next = "{\"$ref\":\"#/$defs/N" + (index + 1) + "\"}";
      definitions.append("\"N").append(index).append("\":{\"allOf\":[")
          .append(next).append(',').append(next).append("]},");
    }

    InvalidSchema refusal = refusalOf("{\"$ref\":\"#/$defs/N0\",\"$defs\":{"
        + definitions + "\"N20\":" + object("\"a\":" + TEXT) + "}}");

    assertEquals(TOO_MANY_PARTS, refusal.getMessage());
  }

  @Test
  void refusesAChainOfReferencesThatIsTooLong() {
    StringBuilder definitions = new StringBuilder();
    for (int index = 0; index < 150; index++) {
      definitions.append("\"N").append(index)
          .append("\":{\"$ref\":\"#/$defs/N").append(index + 1)
          .append("\"},");
    }

    InvalidSchema refusal = refusalOf("{\"$ref\":\"#/$defs/N0\",\"$defs\":{"
        + definitions + "\"N150\":" + object("\"a\":" + TEXT) + "}}");

    assertEquals(TOO_MANY_PARTS, refusal.getMessage());
  }

  static Stream<Arguments> notConverted() {
    String notAnObject = "O arquivo precisa descrever um objeto ou uma lista de objetos.";
    return Stream.of(Arguments.of(TEXT, notAnObject),
        Arguments.of("[]", notAnObject), Arguments.of("true", notAnObject),
        Arguments.of("{}", notAnObject),
        Arguments.of("{\"type\":\"array\"}", notAnObject),
        Arguments.of("{\"type\":\"array\",\"items\":" + TEXT + "}",
            notAnObject),
        Arguments.of("{\"$ref\":\"https://outro.com/pedido.json\"}",
            "O esquema refere \"https://outro.com/pedido.json\", que está"
                + " fora do arquivo. Nada é buscado em outro endereço, e essa"
                + " parte ficou de fora."),
        Arguments.of("{\"type\":\"array\",\"items\":{\"$ref\":\"#/x\","
            + "\"allOf\":[{\"type\":\"object\"},{\"type\":\"string\"}]}}",
            "O esquema refere \"#/x\", que não existe no arquivo, e essa"
                + " parte ficou de fora."),
        Arguments.of("{\"$schema\":\"http://json-schema.org/draft-04/schema#\""
            + "}",
            "O dialeto \"http://json-schema.org/draft-04/schema#\" não"
                + " é aceito. Use o JSON Schema 2020-12, o 2019-09 ou o draft"
                + " 7."));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("notConverted")
  void refusesTheFileThatDoesNotDescribeAnObject(String text,
      String message) {
    assertEquals(message, refusalOf(text).getMessage());
  }

  /** O trecho que o Jackson citaria não pode chegar ao log. */
  @ParameterizedTest
  @ValueSource(strings = {
      "{\"segredo\":", "{} {}", "<xsd:schema/>"})
  void refusesTheTextThatIsNotJsonWithoutEchoingIt(String text) {
    InvalidSchema refusal = refusalOf(text);

    assertEquals("O arquivo não é um JSON válido.", refusal.getMessage());
    assertNull(refusal.getCause());
  }

  @Test
  void refusesATextBeyondTheLimit() {
    String fitting = object("\"a\":" + TEXT);
    String filled = fitting
        + " ".repeat(JsonSchemaConverter.MAX_TEXT - fitting.length());

    assertTrue(JsonSchemaConverter.convert(filled).omissions().isEmpty());
    assertEquals("O arquivo tem mais de 512000 caracteres.",
        refusalOf(filled + " ").getMessage());
  }
}
