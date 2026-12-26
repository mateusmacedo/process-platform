package dev.processplatform.process.graph.domain.model;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** O que cada campo e cada objeto de uma estrutura de dados respeita. */
final class ItemFields {

  private ItemFields() {
  }

  /** Os campos de um objeto, sem dois com o mesmo nome. */
  static <T extends ItemField> List<T> withoutRepeatedNames(List<T> fields) {
    Set<String> names = new HashSet<>();
    for (ItemField field : fields) {
      if (!names.add(field.name())) {
        throw new IllegalArgumentException(
            "a estrutura repete o campo " + field.name());
      }
    }
    return List.copyOf(fields);
  }

  static void requireNameAndTitle(String name, String title) {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(title, "title");
    if (name.isBlank()) {
      throw new IllegalArgumentException("o campo precisa de um nome");
    }
  }
}
