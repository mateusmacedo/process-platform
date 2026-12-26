package dev.processplatform.process.document;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ListField;
import dev.processplatform.process.graph.domain.model.ObjectField;

/**
 * Escreve a estrutura de um item de dados no formato que o documento guarda e
 * que o {@link StructureReader} lê.
 */
public final class StructureWriter {

  private StructureWriter() {
  }

  /** A estrutura em JSON Schema, sem documento de origem. */
  public static ObjectNode write(ItemDeclaration.Structure structure) {
    return write(structure, null);
  }

  /** A estrutura por cima da que o documento já trazia. */
  static ObjectNode write(ItemDeclaration.Structure structure,
      JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put(StructureReader.TYPE, StructureReader.OBJECT);
    writeFields(written, structure.fields());
    return written;
  }

  private static void writeFields(ObjectNode target,
      List<? extends ItemField> fields) {
    ObjectNode old = DocumentWriter
        .copyOf(target.get(StructureReader.PROPERTIES));
    ObjectNode properties = target.putObject(StructureReader.PROPERTIES);
    ArrayNode required = DocumentWriter.JSON.arrayNode();
    for (ItemField field : fields) {
      properties.set(field.name(), field(field, old.get(field.name())));
      if (field.required()) {
        required.add(field.name());
      }
    }
    if (required.isEmpty()) {
      target.remove(StructureReader.REQUIRED);
    } else {
      target.set(StructureReader.REQUIRED, required);
    }
  }

  private static ObjectNode field(ItemField field, JsonNode source) {
    return switch (field) {
      case ActivityField simple -> {
        ObjectNode written = started(schemaType(simple.type()),
            simple.title(), source);
        writeSimple(written, simple.type(), simple.options());
        yield written;
      }
      case ObjectField object -> {
        ObjectNode written = started(StructureReader.OBJECT, object.title(),
            source);
        writeFields(written, object.fields());
        yield written;
      }
      case ListField list -> {
        ObjectNode written = started(StructureReader.ARRAY, list.title(),
            source);
        written.set(StructureReader.ITEMS,
            item(list.item(), written.get(StructureReader.ITEMS)));
        yield written;
      }
    };
  }

  private static ObjectNode item(ListField.Item item, JsonNode source) {
    return switch (item) {
      case ListField.SimpleItem(var type, var options) -> {
        ObjectNode written = started(schemaType(type), "", source);
        writeSimple(written, type, options);
        yield written;
      }
      case ListField.ObjectItem(var fields) -> {
        ObjectNode written = started(StructureReader.OBJECT, "", source);
        writeFields(written, fields);
        yield written;
      }
    };
  }

  private static ObjectNode started(String type, String title,
      JsonNode source) {
    ObjectNode written = DocumentWriter
        .copyOf(sameShape(type, source) ? source : null);
    written.put(StructureReader.TYPE, type);
    DocumentWriter.putOrRemove(written, StructureReader.TITLE,
        title.isEmpty() ? null : title);
    return written;
  }

  /**
   * WHY: o campo que deixou de ser objeto ou lista, ou que passou a ser, não
   * herda os membros do tipo antigo, que a leitura recusaria.
   */
  private static boolean sameShape(String type, JsonNode source) {
    if (source == null) {
      return false;
    }
    String before = source.path(StructureReader.TYPE).asText();
    return before.equals(type) || isSimple(before) && isSimple(type);
  }

  private static boolean isSimple(String type) {
    return !StructureReader.OBJECT.equals(type)
        && !StructureReader.ARRAY.equals(type);
  }

  private static void writeSimple(ObjectNode written,
      ActivityField.Type type, List<String> options) {
    DocumentWriter.putOrRemove(written, StructureReader.FORMAT,
        type == ActivityField.Type.DATE ? StructureReader.DATE : null);
    if (type == ActivityField.Type.CHOICE) {
      written.set(StructureReader.ENUM, DeclarationWriter.texts(options));
    } else {
      written.remove(StructureReader.ENUM);
    }
  }

  private static String schemaType(ActivityField.Type type) {
    return switch (type) {
      case TEXT, DATE, CHOICE -> StructureReader.STRING;
      case NUMBER -> StructureReader.NUMBER;
      case BOOLEAN -> StructureReader.BOOLEAN;
    };
  }
}
