package dev.processplatform.process.document;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Junta num só esquema o que o arquivo espalha: o que o próprio esquema
 * declara, que vale primeiro, o alvo do {@code $ref} e as partes do
 * {@code allOf}.
 *
 * <p>
 * NOTE: só segue referência para dentro do documento; nada é buscado em outro
 * endereço.
 */
final class SchemaFlattener {

  /**
   * WHY: poucas linhas com referências cruzadas abrem em milhões de partes; o
   * teto recusa o arquivo antes de ele ocupar o serviço.
   */
  private static final int MAX_PARTS = 10_000;

  /** As referências e as partes de {@code allOf} abertas ao mesmo tempo. */
  private static final int MAX_NESTING = 100;

  private static final String REF = "$ref";
  private static final String ALL_OF = "allOf";
  private static final Set<String> CONTESTED = Set.of(StructureReader.TYPE,
      StructureReader.FORMAT, StructureReader.ENUM, StructureReader.ITEMS);

  private final JsonNode document;
  private final SchemaOmissions omissions;
  private int parts;
  private int nesting;

  SchemaFlattener(JsonNode document, SchemaOmissions omissions) {
    this.document = document;
    this.omissions = omissions;
  }

  /** Vazio quando a referência do próprio esquema não se resolve. */
  Optional<FlatSchema> flatten(JsonNode schema, SchemaPlace at) {
    FlatSchema flat = new FlatSchema(DocumentWriter.JSON.objectNode(),
        new LinkedHashSet<>());
    boolean whole = collect(schema, at, new HashSet<>(), flat);
    return whole ? Optional.of(flat) : Optional.empty();
  }

  private boolean collect(JsonNode schema, SchemaPlace at, Set<String> open,
      FlatSchema into) {
    nesting++;
    count(schema);
    for (Map.Entry<String, JsonNode> member : schema.properties()) {
      merge(member.getKey(), member.getValue(), at, into.members());
    }
    JsonNode reference = schema.path(REF);
    boolean whole = reference.isMissingNode()
        || follow(reference.asText(), at, open, into);
    if (whole && schema.path(ALL_OF).isArray()) {
      for (JsonNode part : schema.path(ALL_OF)) {
        collect(part, at, open, into);
      }
    }
    nesting--;
    return whole;
  }

  private void count(JsonNode schema) {
    parts++;
    for (JsonNode member : schema) {
      parts += 1 + member.size();
    }
    if (parts > MAX_PARTS || nesting > MAX_NESTING) {
      throw new InvalidSchema("O esquema abre em partes demais quando as"
          + " referências são seguidas. Traga um esquema menor.");
    }
  }

  private boolean follow(String address, SchemaPlace at, Set<String> open,
      FlatSchema into) {
    if (!address.isBlank() && !address.startsWith("#")) {
      omissions.externalReference(at, address);
      return false;
    }
    if (open.contains(address)) {
      omissions.circularReference(at, address);
      return false;
    }
    JsonNode target = find(address);
    if (target.isMissingNode()) {
      omissions.unresolvedReference(at, address);
      return false;
    }
    open.add(address);
    into.references().add(address);
    boolean whole = collect(target, at, open, into);
    open.remove(address);
    return whole;
  }

  private JsonNode find(String address) {
    if (address.isBlank()) {
      return MissingNode.getInstance();
    }
    String pointer = pointerOf(address);
    if (pointer.isEmpty()) {
      return document;
    }
    return pointer.startsWith("/")
        ? document.at(pointer)
        : MissingNode.getInstance();
  }

  /**
   * WHY: o que vem depois do {@code #} pode trazer {@code %20} de URI; o que
   * não é uma URI válida vale como está escrito.
   */
  private static String pointerOf(String address) {
    try {
      return new URI(address).getFragment();
    } catch (URISyntaxException unescaped) {
      return address.substring(1);
    }
  }

  private void merge(String name, JsonNode value, SchemaPlace at,
      ObjectNode into) {
    if (REF.equals(name) || ALL_OF.equals(name)) {
      return;
    }
    if (StructureReader.PROPERTIES.equals(name)) {
      mergeProperties(value, at, into);
    } else if (value instanceof ArrayNode names
        && StructureReader.REQUIRED.equals(name)) {
      mergeRequired(names, into);
    } else {
      JsonNode first = into.putIfAbsent(name, value);
      if (first != null && CONTESTED.contains(name) && !first.equals(value)) {
        omissions.conflictingField(at);
      }
    }
  }

  private void mergeProperties(JsonNode properties, SchemaPlace at,
      ObjectNode into) {
    ObjectNode merged = into
        .get(StructureReader.PROPERTIES) instanceof ObjectNode earlier
            ? earlier
            : into.putObject(StructureReader.PROPERTIES);
    for (Map.Entry<String, JsonNode> property : properties.properties()) {
      JsonNode first = merged.putIfAbsent(property.getKey(),
          property.getValue());
      if (first != null && !first.equals(property.getValue())) {
        omissions.conflictingField(at.child(property.getKey()));
      }
    }
  }

  private static void mergeRequired(ArrayNode names, ObjectNode into) {
    ArrayNode merged = into
        .get(StructureReader.REQUIRED) instanceof ArrayNode earlier
            ? earlier
            : into.putArray(StructureReader.REQUIRED);
    merged.addAll(names);
  }
}
