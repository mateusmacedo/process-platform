package dev.processplatform.process.document;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.document.SchemaShape.Kind;
import dev.processplatform.process.graph.domain.model.StructureLimits;

/**
 * Diz o que um esquema perdeu ao virar campo: por que ele ficou de fora ou,
 * quando entrou, sem o que entrou.
 */
final class SchemaLosses {

  static final String DESCRIPTION = "description";

  private static final Set<String> NOT_SUPPORTED = Set.of("oneOf", "anyOf",
      "not", "patternProperties");

  /** As que organizam o arquivo e não dizem nada do valor. */
  private static final Set<String> STRUCTURAL = Set.of(StructureReader.SCHEMA,
      "$id", "$anchor", "$comment", "$defs", "definitions");

  private static final Set<String> OBJECT_KEYWORDS = Set.of(
      StructureReader.TYPE, StructureReader.PROPERTIES,
      StructureReader.REQUIRED, StructureReader.ADDITIONAL_PROPERTIES);
  private static final Set<String> LIST_KEYWORDS = Set
      .of(StructureReader.TYPE, StructureReader.ITEMS);
  private static final Set<String> SIMPLE_KEYWORDS = Set
      .of(StructureReader.TYPE, StructureReader.ENUM);

  private final SchemaOmissions omissions;

  SchemaLosses(SchemaOmissions omissions) {
    this.omissions = omissions;
  }

  /** O campo entrou; {@code schema} é o esquema dele, já junto. */
  void ofField(JsonNode schema, Kind kind, SchemaPlace at) {
    if (schema.path(StructureReader.TITLE).asText()
        .length() > StructureLimits.MAX_TITLE) {
      omissions.titleTooLong(at);
    }
    ofValue(schema, kind, at, Set.of(StructureReader.TITLE));
  }

  /** O item de uma lista entrou; ele não tem rótulo próprio. */
  void ofItem(JsonNode schema, Kind kind, SchemaPlace at) {
    ofValue(schema, kind, at, Set.of());
  }

  /** A raiz entrou; a descrição dela não se perde. */
  void ofRoot(JsonNode schema, Kind kind, SchemaPlace at) {
    reportNotSupported(schema, at, true);
    reportDropped(schema, kind, at, Set.of(DESCRIPTION));
  }

  private void ofValue(JsonNode schema, Kind kind, SchemaPlace at,
      Set<String> kept) {
    reportNotSupported(schema, at, true);
    boolean listed = !SchemaOptions.accepted(schema).isEmpty();
    if (schema.has(StructureReader.ENUM) && !(listed && kind == Kind.TEXT)) {
      omissions.optionsNotAccepted(at);
    }
    List<String> known = new ArrayList<>(kept);
    if (kind == Kind.TEXT && !listed) {
      known.add(StructureReader.FORMAT);
      formatOf(schema)
          .filter(format -> !StructureReader.DATE.equals(format))
          .ifPresent(format -> omissions.formatAsText(at, format));
    }
    if (schema.has(DESCRIPTION)) {
      known.add(DESCRIPTION);
      omissions.descriptionDropped(at);
    }
    reportDropped(schema, kind, at, Set.copyOf(known));
  }

  static Optional<String> formatOf(JsonNode schema) {
    return Optional.ofNullable(schema.path(StructureReader.FORMAT)
        .textValue());
  }

  /** O valor ficou de fora. */
  void leftOut(FlatSchema schema, SchemaShape shape, SchemaPlace at) {
    boolean blocked = reportNotSupported(schema.members(), at, false);
    if (blocked && isUntold(schema, shape)) {
      return;
    }
    switch (shape.kind()) {
      case OBJECT -> leftOutObject(schema, at);
      case LIST -> omissions.listItemNotSupported(at);
      case MISSING -> omissions.typeMissing(at);
      default -> omissions.typeNotSupported(at, shape.declared());
    }
  }

  /**
   * Se o esquema não diz os campos nem o tipo do valor: o que faltou é o que a
   * palavra sem suporte diria, e ela já foi citada.
   */
  private static boolean isUntold(FlatSchema schema, SchemaShape shape) {
    return switch (shape.kind()) {
      case OBJECT -> !schema.members().has(StructureReader.PROPERTIES);
      case MISSING -> true;
      default -> false;
    };
  }

  private void leftOutObject(FlatSchema schema, SchemaPlace at) {
    if (at.level() < StructureLimits.MAX_DEPTH) {
      omissions.objectWithoutFields(at);
      return;
    }
    Optional<String> repeated = schema.references().stream()
        .filter(at.followed()::contains).findFirst();
    if (repeated.isPresent()) {
      omissions.circularReference(at, repeated.get());
    } else {
      omissions.depthLimit(at);
    }
  }

  private boolean reportNotSupported(JsonNode schema, SchemaPlace at,
      boolean kept) {
    List<String> found = new ArrayList<>();
    for (Map.Entry<String, JsonNode> member : schema.properties()) {
      if (isNotSupported(member.getKey(), member.getValue())) {
        found.add(member.getKey());
      }
    }
    for (String keyword : found) {
      omissions.keywordNotSupported(at, keyword, kept);
    }
    return !found.isEmpty();
  }

  private static boolean isNotSupported(String keyword, JsonNode value) {
    return NOT_SUPPORTED.contains(keyword)
        || StructureReader.ADDITIONAL_PROPERTIES.equals(keyword)
            && value.isObject();
  }

  private void reportDropped(JsonNode schema, Kind kind, SchemaPlace at,
      Set<String> kept) {
    Set<String> known = keywordsOf(kind);
    List<String> dropped = new ArrayList<>();
    for (Map.Entry<String, JsonNode> member : schema.properties()) {
      String keyword = member.getKey();
      if (!known.contains(keyword) && !kept.contains(keyword)
          && !STRUCTURAL.contains(keyword)
          && !isNotSupported(keyword, member.getValue())) {
        dropped.add(keyword);
      }
    }
    if (!dropped.isEmpty()) {
      omissions.keywordsDropped(at, dropped);
    }
  }

  private static Set<String> keywordsOf(Kind kind) {
    return switch (kind) {
      case OBJECT -> OBJECT_KEYWORDS;
      case LIST -> LIST_KEYWORDS;
      default -> SIMPLE_KEYWORDS;
    };
  }
}
