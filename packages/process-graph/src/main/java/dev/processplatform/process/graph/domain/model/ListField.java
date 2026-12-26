package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;

/** O campo que é uma lista, com o tipo dos itens dela. */
public record ListField(String name, String title, boolean required,
    Item item) implements ItemField {

  public ListField {
    ItemFields.requireNameAndTitle(name, title);
    Objects.requireNonNull(item, "item");
  }

  /** O item de uma lista: um valor simples ou um objeto. */
  public sealed interface Item permits SimpleItem, ObjectItem {
  }

  /**
   * O item de valor simples.
   *
   * <p>
   * NOTE: {@code options} só tem valores no tipo
   * {@link ActivityField.Type#CHOICE}.
   */
  public record SimpleItem(ActivityField.Type type, List<String> options)
      implements
        Item {

    public SimpleItem {
      Objects.requireNonNull(type, "type");
      options = List.copyOf(options);
      if ((type == ActivityField.Type.CHOICE) == options.isEmpty()) {
        throw new IllegalArgumentException("o item da lista: só a lista "
            + "fechada tem valores, e ela precisa de algum");
      }
    }
  }

  /** O item que é um objeto, com os campos dele. */
  public record ObjectItem(List<ItemField> fields) implements Item {

    public ObjectItem {
      fields = ItemFields.withoutRepeatedNames(fields);
    }
  }
}
