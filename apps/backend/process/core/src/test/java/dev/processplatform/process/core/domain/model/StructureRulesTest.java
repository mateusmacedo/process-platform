package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.core.domain.model.TestStructures.declaring;
import static dev.processplatform.process.core.domain.model.TestStructures.item;
import static dev.processplatform.process.core.domain.model.TestStructures.many;
import static dev.processplatform.process.core.domain.model.TestStructures.object;
import static dev.processplatform.process.core.domain.model.TestStructures.objects;
import static dev.processplatform.process.core.domain.model.TestStructures.text;
import static dev.processplatform.process.core.domain.model.TestStructures.texts;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.error;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EscalationDeclaration;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ListField;
import dev.processplatform.process.graph.domain.model.SignalGraphs;

class StructureRulesTest {

  private static List<ValidationIssue> of(ItemField... fields) {
    return DeclarationRules.of(declaring(item("pedido", fields)));
  }

  /** O campo {@code n} com objetos dentro até o nível pedido. */
  private static ItemField nestedTo(int level) {
    ItemField field = text("n");
    for (int at = level; at > 1; at--) {
      field = object("n", field);
    }
    return field;
  }

  @Test
  void acceptsAnObjectAndAListInsideTheLimits() {
    List<ValidationIssue> issues = of(text("numero"),
        object("endereco", text("rua"), object("geo", text("lat"))),
        objects("itens", text("preco")), texts("etiquetas"));

    assertEquals(List.of(), issues);
  }

  @Test
  void refusesTheNameOfAFieldAtAnyDepthNamingItsPath() {
    List<ValidationIssue> issues = of(object("com espaço", text("rua")),
        object("endereco", text("código")),
        objects("itens", object("produto", text("a-b"))));

    assertEquals(List.of("item-property-name:pedido.com espaço",
        "item-property-name:pedido.endereco.código",
        "item-property-name:pedido.itens[].produto.a-b"), keys(issues));
    assertEquals("O campo \"itens[].produto.a-b\" da estrutura \"pedido\""
        + " precisa de um nome de até 40 letras, números ou \"_\".",
        issue(issues, "item-property-name:pedido.itens[].produto.a-b")
            .message());
  }

  @Test
  void refusesTheTitleOfAFieldInsideAnotherAndOfAList() {
    ActivityField street = ActivityField.of("rua", "x".repeat(81),
        ActivityField.Type.TEXT, false);
    ListField list = new ListField("itens", "x".repeat(81), false,
        new ListField.ObjectItem(List.of(text("preco"))));

    List<ValidationIssue> issues = of(object("endereco", street), list);

    assertEquals(List.of("item-property-title:pedido.endereco.rua",
        "item-property-title:pedido.itens"), keys(issues));
    assertEquals("O campo \"endereco.rua\" da estrutura \"pedido\" tem um"
        + " título com mais de 80 caracteres.", issues.get(0).message());
  }

  @Test
  void refusesAClosedListOutOfBoundsInsideAnObjectAndInAnItem() {
    ActivityField uf = ActivityField.choice("uf", "", false,
        Collections.nCopies(51, "SP"));
    ListField channels = new ListField("canais", "", false,
        new ListField.SimpleItem(ActivityField.Type.CHOICE,
            List.of("x".repeat(81))));

    List<ValidationIssue> issues = of(object("endereco", uf), channels);

    assertEquals(List.of("item-property-options:pedido.endereco.uf",
        "item-property-options:pedido.canais[]"), keys(issues));
    assertEquals("O campo \"canais[]\" da estrutura \"pedido\" aceita até 50"
        + " opções de até 80 caracteres.", issues.get(1).message());
  }

  @Test
  void refusesTooManyFieldsInTheSameObjectOrItem() {
    List<ValidationIssue> issues = of(object("endereco", many(31)),
        objects("itens", many(31)), object("cabe", many(30)));

    assertEquals(List.of("item-property-limit:pedido.endereco",
        "item-property-limit:pedido.itens[]"), keys(issues));
    assertEquals("O campo \"endereco\" da estrutura \"pedido\" tem mais de 30"
        + " campos.", issues.get(0).message());
  }

  @Test
  void refusesAStructureDeeperThanTheLimit() {
    assertEquals(List.of(), of(nestedTo(5)));

    List<ValidationIssue> issues = of(nestedTo(6));

    assertEquals(List.of("item-structure-depth:pedido.n.n.n.n.n"),
        keys(issues));
    assertEquals("O campo \"n.n.n.n.n\" da estrutura \"pedido\" passa de 5"
        + " níveis de campos.", issues.get(0).message());
  }

  @Test
  void acceptsAnEmptyObjectAtTheLastLevel() {
    ItemField field = object("n");
    for (int at = 5; at > 1; at--) {
      field = object("n", field);
    }

    assertEquals(List.of(), of(field));
  }

  @Test
  void refusesAStructureWithTooManyFieldsInAll() {
    List<ItemField> objects = new ArrayList<>();
    for (int index = 0; index < 7; index++) {
      objects.add(object("o" + index, many(30)));
    }

    List<ValidationIssue> issues = of(objects.toArray(ItemField[]::new));

    assertEquals(List.of("item-structure-size:pedido"), keys(issues));
    assertEquals("A estrutura \"pedido\" tem mais de 200 campos, contados os"
        + " de dentro.", issues.get(0).message());
  }

  @Test
  void acceptsAnObjectAndAListInThePayloadOfAnEvent() {
    ItemDeclaration order = item("pedido", text("numero"),
        object("endereco", text("rua")), texts("itens"));
    Graph graph = declaring().withDeclarations(new Declarations(
        List.of(order), List.of(error("e", "Falha", "F", "pedido")),
        List.of(),
        List.of(new EscalationDeclaration("s", "Atraso", "A", "pedido",
            List.of(), Map.of())),
        List.of(SignalGraphs.signal("p", "parada", "pedido"))));

    assertEquals(List.of(), DeclarationRules.of(graph));
  }

  @Test
  void acceptsAFlatStructureInThePayloadOfAnEvent() {
    Graph graph = declaring().withDeclarations(
        new Declarations(List.of(item("falha", text("motivo"))),
            List.of(error("e", "Falha", "F", "falha")), List.of()));

    assertEquals(List.of(), DeclarationRules.of(graph));
  }
}
