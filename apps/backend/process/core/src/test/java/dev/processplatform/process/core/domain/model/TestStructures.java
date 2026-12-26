package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ListField;
import dev.processplatform.process.graph.domain.model.ObjectField;

/** As estruturas com objeto e lista que os testes das definições dividem. */
final class TestStructures {

  private TestStructures() {
  }

  static ItemDeclaration item(String id, ItemField... fields) {
    return new ItemDeclaration(id, ItemDeclaration.Kind.INFORMATION, false,
        new ItemDeclaration.Structure(List.of(fields)), List.of(), Map.of());
  }

  static ActivityField text(String name) {
    return ActivityField.of(name, "", ActivityField.Type.TEXT, false);
  }

  static ObjectField object(String name, ItemField... fields) {
    return new ObjectField(name, "", false, List.of(fields));
  }

  static ListField objects(String name, ItemField... fields) {
    return new ListField(name, "", false,
        new ListField.ObjectItem(List.of(fields)));
  }

  static ListField texts(String name) {
    return new ListField(name, "", false,
        new ListField.SimpleItem(ActivityField.Type.TEXT, List.of()));
  }

  /** Campos de texto {@code c0}, {@code c1} e assim por diante. */
  static ItemField[] many(int count) {
    List<ItemField> fields = new ArrayList<>();
    for (int index = 0; index < count; index++) {
      fields.add(text("c" + index));
    }
    return fields.toArray(ItemField[]::new);
  }

  static Graph declaring(ItemDeclaration... items) {
    return graph(List.of(), List.of()).withDeclarations(
        new Declarations(List.of(items), List.of(), List.of()));
  }
}
