package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Os campos de uma estrutura de dados: o simples, o objeto e a lista. */
class ItemFieldsTest {

  private static final ActivityField STREET = ActivityField.of("rua", "Rua",
      ActivityField.Type.TEXT, true);
  private static final ActivityField PRICE = ActivityField.of("preco", "",
      ActivityField.Type.NUMBER, false);
  private static final ObjectField ADDRESS = new ObjectField("endereco",
      "Endereço", true, List.of(STREET));
  private static final ListField ITEMS = new ListField("itens", "Itens", false,
      new ListField.ObjectItem(List.of(PRICE)));

  private static ItemDeclaration item(ItemDeclaration.Structure structure) {
    return new ItemDeclaration("pedido", ItemDeclaration.Kind.INFORMATION,
        false, structure, List.of(), Map.of());
  }

  @Test
  void keepsTheFieldsOfEachLevelInOrder() {
    ItemDeclaration order = item(
        new ItemDeclaration.Structure(List.of(ADDRESS, STREET, ITEMS)));

    assertEquals(List.of(ADDRESS, STREET, ITEMS), order.fields());
    assertEquals(List.of("endereco", "rua", "itens"),
        order.fields().stream().map(ItemField::name).toList());
    assertEquals(List.of("Endereço", "Rua", "Itens"),
        order.fields().stream().map(ItemField::title).toList());
    assertEquals(List.of(true, true, false),
        order.fields().stream().map(ItemField::required).toList());
  }

  @Test
  void givesOnlyTheSimpleFieldsOfTheRootAsProperties() {
    ItemDeclaration order = item(
        new ItemDeclaration.Structure(List.of(ADDRESS, PRICE, ITEMS)));

    assertEquals(List.of(PRICE), order.properties());
  }

  @Test
  void hasNoFieldsWithoutAStructure() {
    ItemDeclaration withoutStructure = item(null);

    assertEquals(List.of(), withoutStructure.fields());
    assertEquals(List.of(), withoutStructure.properties());
  }

  @Test
  void refusesARepeatedNameInsideAnObjectAndInsideAnItem() {
    List<ItemField> repeated = List.of(STREET, STREET);

    IllegalArgumentException inObject = assertThrows(
        IllegalArgumentException.class,
        () -> new ObjectField("endereco", "", false, repeated));
    IllegalArgumentException inItem = assertThrows(
        IllegalArgumentException.class,
        () -> new ListField.ObjectItem(repeated));

    assertEquals("a estrutura repete o campo rua", inObject.getMessage());
    assertEquals("a estrutura repete o campo rua", inItem.getMessage());
  }

  @Test
  void acceptsTheSameNameInDifferentLevels() {
    ObjectField outer = new ObjectField("rua", "", false, List.of(STREET));

    assertEquals("rua", outer.fields().get(0).name());
  }

  @Test
  void refusesAnObjectOrAListWithoutAName() {
    List<ItemField> none = List.of();
    ListField.Item text = new ListField.SimpleItem(ActivityField.Type.TEXT,
        List.of());

    assertThrows(IllegalArgumentException.class,
        () -> new ObjectField(" ", "", false, none));
    assertThrows(IllegalArgumentException.class,
        () -> new ListField("", "", false, text));
    assertThrows(NullPointerException.class,
        () -> new ObjectField(null, "", false, none));
    assertThrows(NullPointerException.class,
        () -> new ListField("itens", null, false, text));
    assertThrows(NullPointerException.class,
        () -> new ListField("itens", "", false, null));
  }

  @Test
  void acceptsValuesOnlyInTheClosedListOfAnItem() {
    List<String> values = List.of("web", "loja");
    List<String> none = List.of();

    ListField.SimpleItem channel = new ListField.SimpleItem(
        ActivityField.Type.CHOICE, values);

    assertEquals(values, channel.options());
    assertThrows(IllegalArgumentException.class,
        () -> new ListField.SimpleItem(ActivityField.Type.CHOICE, none));
    assertThrows(IllegalArgumentException.class,
        () -> new ListField.SimpleItem(ActivityField.Type.TEXT, values));
  }

  @Test
  void doesNotChangeWithTheListItWasBuiltFrom() {
    List<ItemField> fields = new ArrayList<>(List.of(STREET));
    ObjectField address = new ObjectField("endereco", "", false, fields);

    fields.add(PRICE);

    assertEquals(List.of(STREET), address.fields());
  }
}
