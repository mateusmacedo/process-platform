package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.CanonicalGraph.array;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.object;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.string;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ListField;
import dev.processplatform.process.graph.domain.model.ObjectField;

/**
 * A forma canônica dos campos de uma estrutura de dados.
 *
 * <p>
 * WHY: o campo simples escreve os mesmos membros de sempre, para o resumo das
 * versões publicadas antes do objeto e da lista não mudar.
 */
final class CanonicalStructure {

  private static final String TYPE = "type";
  private static final String FIELDS = "fields";
  private static final String OBJECT = "object";

  private CanonicalStructure() {
  }

  static String fields(List<ItemField> fields) {
    List<String> written = new ArrayList<>();
    for (ItemField field : fields) {
      written.add(field(field));
    }
    return array(written);
  }

  private static String field(ItemField field) {
    Map<String, String> members = new TreeMap<>();
    members.put("name", string(field.name()));
    members.put("required", String.valueOf(field.required()));
    members.put("title", string(field.title()));
    switch (field) {
      case ActivityField simple ->
        putSimple(members, simple.type(), simple.options());
      case ObjectField object -> putObject(members, object.fields());
      case ListField list -> {
        members.put(TYPE, string("list"));
        members.put("item", item(list.item()));
      }
    }
    return object(members);
  }

  private static String item(ListField.Item item) {
    Map<String, String> members = new TreeMap<>();
    switch (item) {
      case ListField.SimpleItem(var type, var options) ->
        putSimple(members, type, options);
      case ListField.ObjectItem(var fields) -> putObject(members, fields);
    }
    return object(members);
  }

  private static void putObject(Map<String, String> members,
      List<ItemField> fields) {
    members.put(TYPE, string(OBJECT));
    members.put(FIELDS, fields(fields));
  }

  private static void putSimple(Map<String, String> members,
      ActivityField.Type type, List<String> options) {
    List<String> written = new ArrayList<>();
    for (String option : options) {
      written.add(string(option));
    }
    members.put("options", array(written));
    members.put(TYPE, string(type.stepFieldType()));
  }
}
