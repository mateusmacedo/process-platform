package dev.processplatform.process.graph.domain.model;

import java.util.List;

/** O campo que é um objeto, com os campos dele na ordem do documento. */
public record ObjectField(String name, String title, boolean required,
    List<ItemField> fields) implements ItemField {

  public ObjectField {
    ItemFields.requireNameAndTitle(name, title);
    fields = ItemFields.withoutRepeatedNames(fields);
  }
}
