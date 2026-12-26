package dev.processplatform.process.document;

import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.document.SchemaShape.Kind;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.SchemaConversion;

/**
 * Traduz um JSON Schema livre, trazido de fora, na estrutura de um item de
 * dados (o recorte do ADR 0035), e diz ponto a ponto o que não coube.
 *
 * <p>
 * NOTE: o que sai sempre passa nas regras da estrutura; o que passaria de um
 * limite fica de fora e vai para a lista. O {@code $ref} só é seguido dentro do
 * próprio documento, e nada é buscado em outro endereço.
 */
public final class JsonSchemaConverter {

  /** O maior texto aceito, no tamanho do maior arquivo que passa pelo BFF. */
  public static final int MAX_TEXT = 512_000;

  private static final ObjectMapper JSON = new ObjectMapper()
      .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
  private static final Set<String> DIALECTS = Set.of(
      "json-schema.org/draft/2020-12/schema",
      "json-schema.org/draft/2019-09/schema",
      "json-schema.org/draft-07/schema");
  private static final String ROOT_REFERENCE = "#";

  private final SchemaOmissions omissions = new SchemaOmissions();
  private final SchemaLosses losses = new SchemaLosses(omissions);
  private final SchemaFlattener flattener;
  private final SchemaFields fields;
  private final SchemaPlace root;

  private JsonSchemaConverter(JsonNode document, SchemaPlace root) {
    this.flattener = new SchemaFlattener(document, omissions);
    this.fields = new SchemaFields(flattener, omissions, losses);
    this.root = root;
  }

  /** Converte o texto de um arquivo; o que não dá para ler recusa. */
  public static SchemaConversion convert(String text) {
    if (text.length() > MAX_TEXT) {
      throw new InvalidSchema(
          "O arquivo tem mais de " + MAX_TEXT + " caracteres.");
    }
    return convert(parsed(text));
  }

  /** Converte o esquema, com as referências resolvidas nele mesmo. */
  public static SchemaConversion convert(JsonNode schema) {
    return new JsonSchemaConverter(schema,
        SchemaPlace.root(Set.of(ROOT_REFERENCE))).convertRoot(schema);
  }

  /**
   * Converte o esquema que faz parte de um documento maior, em que as
   * referências se resolvem ({@code #/components/schemas/Pedido}).
   */
  public static SchemaConversion convert(JsonNode schema, JsonNode document) {
    return new JsonSchemaConverter(document, SchemaPlace.root(Set.of()))
        .convertRoot(schema);
  }

  /**
   * WHY: a exceção do Jackson traz um trecho do arquivo; ela não segue como
   * causa, para o conteúdo não chegar ao log.
   */
  private static JsonNode parsed(String text) {
    try {
      return JSON.readTree(text);
    } catch (JsonProcessingException unreadable) {
      throw new InvalidSchema("O arquivo não é um JSON válido.");
    }
  }

  private SchemaConversion convertRoot(JsonNode schema) {
    requireDialect(schema);
    FlatSchema described = resolved(schema, root);
    SchemaPlace at = root.after(described.references());
    boolean collection = kindOf(described) == Kind.LIST;
    FlatSchema object = described;
    if (collection) {
      object = resolved(described.members().path(StructureReader.ITEMS), at);
      losses.ofRoot(described.members(), Kind.LIST, root);
    }
    if (kindOf(object) != Kind.OBJECT) {
      throw new InvalidSchema(
          "O arquivo precisa descrever um objeto ou uma lista de objetos.");
    }
    List<ItemField> found = fields.of(object, at);
    if (found.isEmpty()) {
      omissions.objectWithoutFields(root);
    }
    losses.ofRoot(object.members(), Kind.OBJECT, root);
    String description = descriptionOf(described, object);
    return new SchemaConversion(new ItemDeclaration.Structure(found),
        collection, description, omissions.found());
  }

  private static void requireDialect(JsonNode schema) {
    JsonNode declared = schema.path(StructureReader.SCHEMA);
    if (declared.isMissingNode()) {
      return;
    }
    String dialect = declared.asText().replaceFirst("^https?://", "")
        .replaceFirst("#$", "");
    if (!DIALECTS.contains(dialect)) {
      throw new InvalidSchema("O dialeto "
          + SchemaOmissions.quoted(declared.asText())
          + " não é aceito. Use o JSON Schema 2020-12, o 2019-09 ou o draft"
          + " 7.");
    }
  }

  private static Kind kindOf(FlatSchema schema) {
    return SchemaShape.of(schema.members()).kind();
  }

  /** O esquema da raiz ou dos itens dela; sem ele não há o que converter. */
  private FlatSchema resolved(JsonNode schema, SchemaPlace at) {
    return flattener.flatten(schema, at)
        .orElseThrow(() -> new InvalidSchema(
            omissions.found().getLast().message()));
  }

  /**
   * NOTE: a lista e o objeto dos itens podem ter descrição; vale a da lista, e
   * a dos itens vai para o que não coube.
   */
  private String descriptionOf(FlatSchema described, FlatSchema object) {
    String own = textOf(described);
    String inner = textOf(object);
    if (own == null) {
      return inner;
    }
    if (described != object && inner != null) {
      omissions.descriptionDropped(root);
    }
    return own;
  }

  private static String textOf(FlatSchema schema) {
    String description = schema.members().path(SchemaLosses.DESCRIPTION)
        .asText();
    return description.isBlank() ? null : description;
  }
}
