package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.BaseElement;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ListField;
import dev.processplatform.process.graph.domain.model.ObjectField;

/**
 * O que mudou nos campos de uma estrutura de dados entre duas revisões, pelo
 * caminho de cada campo ({@code pedido.itens[].preco}).
 *
 * <p>
 * NOTE: o campo que entrou ou saiu inteiro aparece uma vez, sem os de dentro;
 * quando só o de dentro mudou, aparece só ele.
 */
final class StructureDiff {

  private final String itemId;
  private final List<DeclarationChange> changes = new ArrayList<>();

  private StructureDiff(String itemId) {
    this.itemId = itemId;
  }

  /** Vazia quando a definição que mudou não é uma estrutura de dados. */
  static List<DeclarationChange> between(BaseElement before,
      BaseElement after) {
    if (before instanceof ItemDeclaration old
        && after instanceof ItemDeclaration current) {
      StructureDiff diff = new StructureDiff(current.id());
      diff.compare(old.fields(), current.fields(), "");
      return diff.changes;
    }
    return List.of();
  }

  private void compare(List<ItemField> before, List<ItemField> after,
      String prefix) {
    Map<String, ItemField> old = new LinkedHashMap<>();
    for (ItemField field : before) {
      old.put(field.name(), field);
    }
    for (ItemField field : after) {
      ItemField previous = old.remove(field.name());
      String path = prefix + field.name();
      if (previous == null) {
        add(path, RevisionChange.ADDED);
      } else {
        compareField(previous, field, path);
      }
    }
    for (String name : old.keySet()) {
      add(prefix + name, RevisionChange.REMOVED);
    }
  }

  private void compareField(ItemField before, ItemField after, String path) {
    if (!withoutInside(before).equals(withoutInside(after))) {
      add(path, RevisionChange.CHANGED);
    }
    if (before instanceof ObjectField old
        && after instanceof ObjectField current) {
      compare(old.fields(), current.fields(), path + ".");
    }
    if (itemOf(before) instanceof ListField.ObjectItem(var old)
        && itemOf(after) instanceof ListField.ObjectItem(var current)) {
      compare(old, current, path + "[].");
    }
  }

  private static ListField.Item itemOf(ItemField field) {
    return field instanceof ListField list ? list.item() : null;
  }

  /** O campo sem os de dentro, que são comparados um a um. */
  private static ItemField withoutInside(ItemField field) {
    return switch (field) {
      case ActivityField simple -> simple;
      case ObjectField object -> new ObjectField(object.name(),
          object.title(), object.required(), List.of());
      case ListField list -> list.item() instanceof ListField.ObjectItem
          ? new ListField(list.name(), list.title(), list.required(),
              new ListField.ObjectItem(List.of()))
          : list;
    };
  }

  private void add(String path, RevisionChange change) {
    String id = itemId + "." + path;
    changes.add(new DeclarationChange(id, id, "Campo da estrutura de dados",
        change));
  }
}
