package dev.processplatform.process.document;

import static dev.processplatform.process.document.SchemaSamples.json;
import static dev.processplatform.process.document.SchemaSamples.messageOf;
import static dev.processplatform.process.document.SchemaSamples.object;
import static dev.processplatform.process.document.SchemaSamples.omitted;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.SchemaConversion;

/** O que não cabe na estrutura, com o caminho e o motivo de cada ponto. */
class JsonSchemaOmissionsTest {

  private static final String KEPT = "\"fica\":{\"type\":\"string\"}";

  /** Converte o esquema com a propriedade {@code a} ao lado de outra. */
  private static SchemaConversion withField(String schema) {
    return JsonSchemaConverter.convert(object("\"a\":" + schema + "," + KEPT));
  }

  private static List<String> names(SchemaConversion conversion) {
    return conversion.structure().fields().stream().map(ItemField::name)
        .toList();
  }

  static Stream<Arguments> leftOut() {
    return Stream.of(
        Arguments.of("{\"oneOf\":[{\"type\":\"string\"},"
            + "{\"type\":\"number\"}]}", "keyword-not-supported a",
            "O campo \"a\" usa \"oneOf\", que não cabe na estrutura, e ficou"
                + " de fora."),
        Arguments.of("{\"type\":\"object\",\"additionalProperties\":"
            + "{\"type\":\"string\"}}", "keyword-not-supported a",
            "O campo \"a\" usa \"additionalProperties\", que não cabe na"
                + " estrutura, e ficou de fora."),
        Arguments.of("{\"type\":\"object\"}", "object-without-fields a",
            "O campo \"a\" é um objeto sem nenhum campo que coubesse e ficou"
                + " de fora."),
        Arguments.of("{\"title\":\"A\"}", "type-missing a",
            "O campo \"a\" não declara um tipo e ficou de fora."),
        Arguments.of("true", "type-missing a",
            "O campo \"a\" não declara um tipo e ficou de fora."),
        Arguments.of("{\"type\":[\"string\",\"integer\"]}",
            "type-not-supported a",
            "O campo \"a\" tem o tipo \"string ou integer\", que não cabe na"
                + " estrutura, e ficou de fora."),
        Arguments.of("{\"type\":\"null\"}", "type-not-supported a",
            "O campo \"a\" tem o tipo \"null\", que não cabe na estrutura, e"
                + " ficou de fora."),
        Arguments.of("{\"type\":\"array\"}", "list-item-not-supported a",
            "O campo \"a\" é uma lista cujos itens não cabem na estrutura e"
                + " ficou de fora. Entram listas de valores simples ou de"
                + " objetos."),
        Arguments.of("{\"$ref\":\"https://outro.com/cliente.json\"}",
            "external-reference a",
            "O campo \"a\" refere \"https://outro.com/cliente.json\", que está"
                + " fora do arquivo. Nada é buscado em outro endereço, e essa"
                + " parte ficou de fora."),
        Arguments.of("{\"$ref\":\"#/$defs/Nada\"}", "unresolved-reference a",
            "O campo \"a\" refere \"#/$defs/Nada\", que não existe no"
                + " arquivo, e essa parte ficou de fora."),
        Arguments.of("{\"$ref\":\"#cliente\"}", "unresolved-reference a",
            "O campo \"a\" refere \"#cliente\", que não existe no arquivo, e"
                + " essa parte ficou de fora."),
        Arguments.of("{\"$ref\":\"\"}", "unresolved-reference a",
            "O campo \"a\" refere \"\", que não existe no arquivo, e essa"
                + " parte ficou de fora."));
  }

  @ParameterizedTest(name = "{1}: {0}")
  @MethodSource("leftOut")
  void leavesOutOnlyTheFieldThatDoesNotFit(String schema, String omission,
      String message) {
    SchemaConversion conversion = withField(schema);

    assertEquals(List.of("fica"), names(conversion));
    assertEquals(List.of(omission), omitted(conversion));
    assertEquals(message, conversion.omissions().get(0).message());
  }

  static Stream<Arguments> keptWithout() {
    return Stream.of(
        Arguments.of("{\"type\":\"string\",\"format\":\"date-time\"}",
            "format-as-text a",
            "O campo \"a\" tem o formato \"date-time\", que não cabe na"
                + " estrutura, e entrou como texto."),
        Arguments.of("{\"type\":\"string\",\"description\":\"Uma nota.\"}",
            "description-dropped a",
            "O campo \"a\" entrou sem a descrição, que a estrutura não"
                + " guarda."),
        Arguments.of("{\"type\":\"string\",\"minLength\":1,"
            + "\"maxLength\":9}", "keywords-dropped a",
            "O campo \"a\" entrou sem \"minLength, maxLength\", que a"
                + " estrutura não guarda."),
        Arguments.of("{\"type\":\"integer\",\"enum\":[1,2]}",
            "options-not-accepted a",
            "O campo \"a\" entrou sem a lista de valores: ela aceita até 50"
                + " textos de até 80 caracteres."),
        Arguments.of("{\"type\":\"string\",\"enum\":[]}",
            "options-not-accepted a",
            "O campo \"a\" entrou sem a lista de valores: ela aceita até 50"
                + " textos de até 80 caracteres."),
        Arguments.of("{\"type\":\"string\",\"title\":\"" + "x".repeat(81)
            + "\"}", "title-too-long a",
            "O campo \"a\" entrou sem o título, que tem mais de 80"
                + " caracteres; vale o nome."),
        Arguments.of("{\"type\":\"object\",\"properties\":{" + KEPT
            + "},\"anyOf\":[{}]}", "keyword-not-supported a",
            "O campo \"a\" usa \"anyOf\", que não cabe na estrutura, e entrou"
                + " sem essa parte."),
        Arguments.of("{\"allOf\":[{\"type\":\"string\"},"
            + "{\"type\":\"number\"}]}", "conflicting-field a",
            "O campo \"a\" aparece mais de uma vez com formas diferentes;"
                + " ficou a primeira."));
  }

  @ParameterizedTest(name = "{1}: {0}")
  @MethodSource("keptWithout")
  void keepsTheFieldAndTellsWhatItLost(String schema, String omission,
      String message) {
    SchemaConversion conversion = withField(schema);

    assertEquals(List.of("a", "fica"), names(conversion));
    assertEquals(List.of(omission), omitted(conversion));
    assertEquals(message, conversion.omissions().get(0).message());
  }

  @Test
  void tellsWhetherThePropertyWithARefusedNameWasRequired() {
    SchemaConversion conversion = JsonSchemaConverter.convert("""
        {"type":"object","properties":{"preço":{"type":"number"},
          "data-emissao":{"type":"string"},"nota":{"type":"string"}},
         "required":["preço"]}
        """);

    assertEquals(List.of("nota"), names(conversion));
    assertEquals(
        List.of("name-not-accepted preço", "name-not-accepted data-emissao"),
        omitted(conversion));
    assertEquals("A propriedade \"preço\" ficou de fora: o nome de um campo"
        + " tem até 40 letras sem acento, números ou \"_\". Ela era"
        + " obrigatória.", conversion.omissions().get(0).message());
    assertEquals("A propriedade \"data-emissao\" ficou de fora: o nome de um"
        + " campo tem até 40 letras sem acento, números ou \"_\". Ela não era"
        + " obrigatória.", conversion.omissions().get(1).message());
  }

  @Test
  void namesThePathOfWhatIsInsideAnObjectAndAList() {
    SchemaConversion conversion = JsonSchemaConverter.convert("""
        {"type":"object","properties":{
          "endereco":{"type":"object","properties":{
            "rua":{"type":"string"},"geo":{"not":{}}}},
          "itens":{"type":"array","items":{"type":"object","properties":{
            "preco":{"type":"number","minimum":0},
            "peso":{"type":"any"}}}},
          "notas":{"type":"array","items":{"type":"string","title":"Nota",
            "description":"Uma nota."}}}}
        """);

    assertEquals(List.of("endereco", "itens", "notas"), names(conversion));
    assertEquals(List.of("keyword-not-supported endereco.geo",
        "keywords-dropped itens[].preco", "type-not-supported itens[].peso",
        "description-dropped notas[]", "keywords-dropped notas[]"),
        omitted(conversion));
  }

  @Test
  void leavesOutAListInsideAnotherAndAListWithoutAUsefulItem() {
    SchemaConversion conversion = JsonSchemaConverter.convert(object("""
        "matriz":{"type":"array","items":{"type":"array",
          "items":{"type":"number"}}},
        "par":{"type":"array","items":[{"type":"number"}]},
        "livre":{"type":"array","items":{}},
        "fora":{"type":"array","items":{"$ref":"item.json"}},
        """ + KEPT));

    assertEquals(List.of("fica"), names(conversion));
    assertEquals(List.of("list-in-list matriz[]",
        "list-item-not-supported matriz", "list-item-not-supported par",
        "type-missing livre[]", "list-item-not-supported livre",
        "external-reference fora[]", "list-item-not-supported fora"),
        omitted(conversion));
    assertEquals("O campo \"matriz[]\" é uma lista dentro de outra, que não"
        + " cabe na estrutura, e ficou de fora.",
        messageOf(conversion, "list-in-list"));
  }

  @Test
  void keepsTheFirstFormOfAFieldDeclaredTwice() {
    SchemaConversion conversion = JsonSchemaConverter.convert("""
        {"allOf":[{"type":"object","properties":{"a":{"type":"string"}}},
          {"properties":{"a":{"type":"number"}}},
          {"$ref":"base.json"}]}
        """);

    assertEquals(
        List.of(ActivityField.of("a", "", ActivityField.Type.TEXT, false)),
        conversion.structure().fields());
    assertEquals(List.of("conflicting-field a", "external-reference "),
        omitted(conversion));
    assertEquals("O esquema refere \"base.json\", que está fora do arquivo."
        + " Nada é buscado em outro endereço, e essa parte ficou de fora.",
        messageOf(conversion, "external-reference"));
  }

  @Test
  void tellsTheRequiredPropertyThatTheFileDoesNotDeclare() {
    SchemaConversion conversion = JsonSchemaConverter.convert(
        "{\"properties\":{" + KEPT + "},\"required\":[\"valor\"]}");
    SchemaConversion ignored = JsonSchemaConverter.convert(
        "{\"properties\":{" + KEPT + "},\"required\":true}");

    assertEquals(List.of("required-without-field valor"),
        omitted(conversion));
    assertEquals("O arquivo exige \"valor\", mas não declara essa"
        + " propriedade.", conversion.omissions().get(0).message());
    assertEquals(List.of(), ignored.omissions());
  }

  @Test
  void convertsAnObjectWithoutFieldsAndSaysSo() {
    SchemaConversion conversion = JsonSchemaConverter
        .convert(json("{\"type\":\"object\"}"));

    assertEquals(List.of(), conversion.structure().fields());
    assertEquals(List.of("object-without-fields "), omitted(conversion));
    assertEquals("O esquema não tem nenhum campo que coubesse na estrutura.",
        conversion.omissions().get(0).message());
  }

  @Test
  void entersAsTextTheClosedListBeyondTheLimit() {
    StringBuilder many = new StringBuilder("\"x\"");
    for (int index = 0; index < 50; index++) {
      many.append(",\"v").append(index).append('"');
    }

    SchemaConversion conversion = withField("{\"enum\":[" + many + "]}");

    assertEquals(ActivityField.of("a", "", ActivityField.Type.TEXT, false),
        conversion.structure().fields().get(0));
    assertEquals(List.of("options-not-accepted a"), omitted(conversion));
  }

  @Test
  void shortensALongNameInThePathAndInTheMessage() {
    String name = "x".repeat(200);

    SchemaConversion conversion = JsonSchemaConverter
        .convert(object("\"" + name + "\":{\"type\":\"string\"}," + KEPT));

    assertEquals("x".repeat(160) + "...",
        conversion.omissions().get(0).path());
    assertEquals("A propriedade \"" + "x".repeat(80) + "...\" ficou de fora:"
        + " o nome de um campo tem até 40 letras sem acento, números ou"
        + " \"_\". Ela não era obrigatória.",
        conversion.omissions().get(0).message());
  }
}
