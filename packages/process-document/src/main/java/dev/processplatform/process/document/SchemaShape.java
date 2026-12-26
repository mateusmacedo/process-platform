package dev.processplatform.process.document;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * O que um esquema já junto diz do valor.
 *
 * @param nullable
 *          se {@code null} é um valor aceito
 * @param declared
 *          os nomes do {@code type}, como o arquivo os escreve
 */
record SchemaShape(Kind kind, boolean nullable, List<String> declared) {

  private static final String NULL = "null";

  enum Kind {
    OBJECT,
    LIST,
    TEXT,
    NUMBER,
    BOOLEAN,
    NOT_SUPPORTED,
    MISSING;

    private static Kind of(String type) {
      return switch (type) {
        case StructureReader.OBJECT -> OBJECT;
        case StructureReader.ARRAY -> LIST;
        case StructureReader.STRING -> TEXT;
        case StructureReader.NUMBER, "integer" -> NUMBER;
        case StructureReader.BOOLEAN -> BOOLEAN;
        default -> NOT_SUPPORTED;
      };
    }
  }

  static SchemaShape of(JsonNode schema) {
    List<String> declared = declaredTypes(schema.path(StructureReader.TYPE));
    boolean nullable = declared.contains(NULL)
        || hasNull(schema.path(StructureReader.ENUM));
    Kind kind = declared.isEmpty() ? inferred(schema) : kindOf(declared);
    return new SchemaShape(kind, nullable, declared);
  }

  private static List<String> declaredTypes(JsonNode type) {
    List<String> declared = new ArrayList<>();
    if (type.isTextual()) {
      declared.add(type.textValue());
    }
    if (type.isArray()) {
      for (JsonNode name : type) {
        declared.add(name.asText());
      }
    }
    return declared;
  }

  private static Kind kindOf(List<String> declared) {
    Set<Kind> kinds = EnumSet.noneOf(Kind.class);
    for (String type : declared) {
      if (!NULL.equals(type)) {
        kinds.add(Kind.of(type));
      }
    }
    return kinds.size() == 1 ? kinds.iterator().next() : Kind.NOT_SUPPORTED;
  }

  /**
   * WHY: muito arquivo declara {@code properties}, {@code items} ou uma lista
   * de textos sem repetir o {@code type}, e o tipo fica claro mesmo assim.
   */
  private static Kind inferred(JsonNode schema) {
    if (schema.has(StructureReader.PROPERTIES)) {
      return Kind.OBJECT;
    }
    if (schema.has(StructureReader.ITEMS)) {
      return Kind.LIST;
    }
    return SchemaOptions.texts(schema).isEmpty() ? Kind.MISSING : Kind.TEXT;
  }

  private static boolean hasNull(JsonNode options) {
    for (JsonNode option : options) {
      if (option.isNull()) {
        return true;
      }
    }
    return false;
  }
}
