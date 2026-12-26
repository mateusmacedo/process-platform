package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestStructures.declaring;
import static dev.processplatform.process.core.domain.model.TestStructures.item;
import static dev.processplatform.process.core.domain.model.TestStructures.object;
import static dev.processplatform.process.core.domain.model.TestStructures.objects;
import static dev.processplatform.process.core.domain.model.TestStructures.text;
import static dev.processplatform.process.core.domain.model.TestStructures.texts;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ListField;
import dev.processplatform.process.graph.domain.model.ObjectField;

class StructureDiffTest {

  /** Cada mudança entre as duas estruturas do item {@code pedido}. */
  private static List<String> changes(ItemField before, ItemField after) {
    return changes(item("pedido", before), item("pedido", after));
  }

  private static List<String> changes(ItemDeclaration before,
      ItemDeclaration after) {
    List<String> changes = new ArrayList<>();
    for (DeclarationChange change : RevisionDiff
        .between(declaring(before), declaring(after)).declarations()) {
      changes.add(change.change() + " " + change.declarationId());
    }
    return changes;
  }

  @Test
  void namesTheFieldThatChangedInsideTheStructure() {
    ItemDeclaration before = item("pedido",
        object("endereco", text("rua"), text("cep")));
    ItemDeclaration after = item("pedido", object("endereco", text("rua"),
        ActivityField.of("cep", "CEP", ActivityField.Type.TEXT, false)));

    List<DeclarationChange> changes = RevisionDiff
        .between(declaring(before), declaring(after)).declarations();

    assertEquals(List.of(
        new DeclarationChange("pedido", "pedido", "Estrutura de dados",
            RevisionChange.CHANGED),
        new DeclarationChange("pedido.endereco.cep", "pedido.endereco.cep",
            "Campo da estrutura de dados", RevisionChange.CHANGED)),
        changes);
  }

  @Test
  void listsTheAddedAndTheRemovedFieldOfAnItem() {
    assertEquals(
        List.of("CHANGED pedido", "ADDED pedido.itens[].preco",
            "REMOVED pedido.itens[].valor"),
        changes(objects("itens", text("sku"), text("valor")),
            objects("itens", text("sku"), text("preco"))));
  }

  @Test
  void listsAnAddedObjectOnceWithoutTheFieldsInside() {
    ItemDeclaration before = item("pedido", text("numero"));
    ItemDeclaration after = item("pedido", text("numero"),
        object("endereco", text("rua"), text("cep")));

    assertEquals(List.of("CHANGED pedido", "ADDED pedido.endereco"),
        changes(before, after));
    assertEquals(List.of("CHANGED pedido", "REMOVED pedido.endereco"),
        changes(after, before));
  }

  @Test
  void listsAFieldThatChangedItsShapeOnce() {
    assertEquals(List.of("CHANGED pedido", "CHANGED pedido.a"),
        changes(text("a"), object("a", text("b"))));
    assertEquals(List.of("CHANGED pedido", "CHANGED pedido.a"),
        changes(object("a", text("b")), objects("a", text("b"))));
    assertEquals(List.of("CHANGED pedido", "CHANGED pedido.a"),
        changes(objects("a", text("b")), texts("a")));
    assertEquals(List.of("CHANGED pedido", "CHANGED pedido.a"),
        changes(texts("a"), objects("a", text("b"))));
  }

  @Test
  void listsTheObjectAndTheInnerFieldWhenBothChanged() {
    ObjectField renamed = new ObjectField("a", "A", true,
        List.of(text("c")));
    ListField required = new ListField("a", "", true,
        new ListField.ObjectItem(List.of(text("c"))));

    assertEquals(
        List.of("CHANGED pedido", "CHANGED pedido.a", "ADDED pedido.a.c",
            "REMOVED pedido.a.b"),
        changes(object("a", text("b")), renamed));
    assertEquals(
        List.of("CHANGED pedido", "CHANGED pedido.a", "ADDED pedido.a[].c",
            "REMOVED pedido.a[].b"),
        changes(objects("a", text("b")), required));
  }

  @Test
  void tellsNothingAboutFieldsThatStayedTheSame() {
    ItemField same = objects("itens", object("produto", text("sku")));
    ItemDeclaration before = item("pedido", same);
    ItemDeclaration kindChanged = new ItemDeclaration("pedido",
        ItemDeclaration.Kind.PHYSICAL, false, before.structure(), List.of(),
        Map.of());

    assertEquals(List.of(), changes(before, before));
    assertEquals(List.of("CHANGED pedido"), changes(before, kindChanged));
  }
}
