package dev.processplatform.process.document;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.document.SchemaShape.Kind;
import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ListField;
import dev.processplatform.process.graph.domain.model.ObjectField;
import dev.processplatform.process.graph.domain.model.StructureLimits;

/** Traduz as propriedades de um esquema nos campos de uma estrutura. */
final class SchemaFields {

  private final SchemaFlattener flattener;
  private final SchemaOmissions omissions;
  private final SchemaLosses losses;
  private int total;

  SchemaFields(SchemaFlattener flattener, SchemaOmissions omissions,
      SchemaLosses losses) {
    this.flattener = flattener;
    this.omissions = omissions;
    this.losses = losses;
  }

  /** Os campos do objeto que couberam, na ordem do arquivo. */
  List<ItemField> of(FlatSchema object, SchemaPlace at) {
    SchemaPlace inside = at.after(object.references());
    Set<String> required = requiredNames(object.members());
    JsonNode properties = object.members().path(StructureReader.PROPERTIES);
    List<ItemField> fields = new ArrayList<>();
    for (Map.Entry<String, JsonNode> property : properties.properties()) {
      String name = property.getKey();
      SchemaPlace place = inside.child(name);
      boolean needed = required.contains(name);
      if (!StructureLimits.acceptsName(name)) {
        omissions.nameNotAccepted(place, needed);
      } else if (fields.size() >= StructureLimits.MAX_FIELDS
          || total >= StructureLimits.MAX_TOTAL_FIELDS) {
        omissions.fieldLimit(place);
      } else {
        field(name, property.getValue(), needed, place)
            .ifPresent(fields::add);
      }
    }
    for (String name : required) {
      if (!properties.has(name)) {
        omissions.requiredWithoutField(inside.child(name));
      }
    }
    return fields;
  }

  private static Set<String> requiredNames(JsonNode object) {
    Set<String> names = new LinkedHashSet<>();
    if (object.path(StructureReader.REQUIRED).isArray()) {
      for (JsonNode name : object.path(StructureReader.REQUIRED)) {
        names.add(name.asText());
      }
    }
    return names;
  }

  /**
   * WHY: o campo conta antes dos de dentro, para o total nunca passar do
   * limite, e deixa de contar quando fica de fora.
   */
  private Optional<ItemField> field(String name, JsonNode schema,
      boolean required, SchemaPlace at) {
    total++;
    Optional<ItemField> field = flattener.flatten(schema, at)
        .flatMap(flat -> converted(name, flat, required, at));
    if (field.isEmpty()) {
      total--;
    }
    return field;
  }

  private Optional<ItemField> converted(String name, FlatSchema schema,
      boolean required, SchemaPlace at) {
    SchemaShape shape = SchemaShape.of(schema.members());
    boolean needed = required && !shape.nullable();
    String title = titleOf(schema.members());
    Optional<ItemField> field = switch (shape.kind()) {
      case OBJECT -> nested(schema, at)
          .map(fields -> new ObjectField(name, title, needed, fields));
      case LIST -> listItem(schema, at)
          .map(item -> new ListField(name, title, needed, item));
      case TEXT, NUMBER, BOOLEAN -> {
        ListField.SimpleItem value = simple(schema.members(), shape.kind());
        yield Optional.of(new ActivityField(name, title, value.type(), needed,
            value.options()));
      }
      case NOT_SUPPORTED, MISSING -> Optional.empty();
    };
    if (field.isPresent()) {
      losses.ofField(schema.members(), shape.kind(), at);
    } else {
      losses.leftOut(schema, shape, at);
    }
    return field;
  }

  /** O rótulo; vazio, vale o nome, como em toda estrutura. */
  private static String titleOf(JsonNode schema) {
    String title = schema.path(StructureReader.TITLE).asText();
    return title.length() > StructureLimits.MAX_TITLE ? "" : title;
  }

  /** Os campos do objeto que está em {@code at}, se algum couber ali. */
  private Optional<List<ItemField>> nested(FlatSchema object,
      SchemaPlace at) {
    if (at.level() >= StructureLimits.MAX_DEPTH) {
      return Optional.empty();
    }
    return Optional.of(of(object, at)).filter(fields -> !fields.isEmpty());
  }

  private Optional<ListField.Item> listItem(FlatSchema list, SchemaPlace at) {
    JsonNode declared = list.members().path(StructureReader.ITEMS);
    if (!declared.isObject()) {
      return Optional.empty();
    }
    SchemaPlace place = at.after(list.references()).item();
    return flattener.flatten(declared, place)
        .flatMap(item -> convertedItem(item, place));
  }

  private Optional<ListField.Item> convertedItem(FlatSchema schema,
      SchemaPlace at) {
    SchemaShape shape = SchemaShape.of(schema.members());
    if (shape.kind() == Kind.LIST) {
      omissions.listInList(at);
      return Optional.empty();
    }
    Optional<ListField.Item> item = switch (shape.kind()) {
      case OBJECT -> nested(schema, at).map(ListField.ObjectItem::new);
      case TEXT, NUMBER, BOOLEAN -> Optional
          .of(simple(schema.members(), shape.kind()));
      default -> Optional.empty();
    };
    if (item.isPresent()) {
      losses.ofItem(schema.members(), shape.kind(), at);
    } else {
      losses.leftOut(schema, shape, at);
    }
    return item;
  }

  /** O tipo e as opções de um valor simples, seja campo ou item de lista. */
  private static ListField.SimpleItem simple(JsonNode schema, Kind kind) {
    if (kind == Kind.NUMBER) {
      return new ListField.SimpleItem(ActivityField.Type.NUMBER, List.of());
    }
    if (kind == Kind.BOOLEAN) {
      return new ListField.SimpleItem(ActivityField.Type.BOOLEAN, List.of());
    }
    List<String> options = SchemaOptions.accepted(schema);
    if (!options.isEmpty()) {
      return new ListField.SimpleItem(ActivityField.Type.CHOICE, options);
    }
    boolean date = SchemaLosses.formatOf(schema)
        .filter(StructureReader.DATE::equals).isPresent();
    return new ListField.SimpleItem(
        date ? ActivityField.Type.DATE : ActivityField.Type.TEXT, List.of());
  }
}
