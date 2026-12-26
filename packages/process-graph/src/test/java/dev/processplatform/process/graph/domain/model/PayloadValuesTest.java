package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.StructureGraphs.customer;
import static dev.processplatform.process.graph.domain.model.StructureGraphs.customerOf;
import static dev.processplatform.process.graph.domain.model.StructureGraphs.itemOf;
import static dev.processplatform.process.graph.domain.model.StructureGraphs.items;
import static dev.processplatform.process.graph.domain.model.StructureGraphs.number;
import static dev.processplatform.process.graph.domain.model.StructureGraphs.object;
import static dev.processplatform.process.graph.domain.model.StructureGraphs.objects;
import static dev.processplatform.process.graph.domain.model.StructureGraphs.text;
import static dev.processplatform.process.graph.domain.model.StructureGraphs.texts;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.PayloadValues.Fitted;

class PayloadValuesTest {

  @Test
  void keepsTheObjectWithTheFieldsTheStructureDeclares() {
    Map<String, Object> written = Map.of("nome", "Ana", "extra", 1,
        "endereco", Map.of("cidade", "Recife", "cep", "50000-000"));

    assertEquals(new Fitted(customerOf("Ana", "Recife"), List.of()),
        PayloadValues.fitted(customer(), written));
  }

  @Test
  void theInnerFieldThatDoesNotFitLeavesTheObjectAlone() {
    Map<String, Object> written = Map.of("nome", 5, "endereco",
        Map.of("cidade", "Recife"));

    assertEquals(
        new Fitted(Map.of("endereco", Map.of("cidade", "Recife")),
            List.of("cliente.nome")),
        PayloadValues.fitted(customer(), written));
  }

  @Test
  void theInnerFieldWithoutAValueIsNotAMisfit() {
    Map<String, Object> written = new HashMap<>();
    written.put("nome", null);

    assertEquals(new Fitted(Map.of(), List.of()),
        PayloadValues.fitted(customer(), written));
  }

  @Test
  void whatIsNotAnObjectNorAListDoesNotFit() {
    assertEquals(new Fitted(null, List.of("cliente")),
        PayloadValues.fitted(customer(), "Ana"));
    assertEquals(new Fitted(null, List.of("itens")),
        PayloadValues.fitted(items(), Map.of("sku", "caixa-c")));
    assertEquals(new Fitted(null, List.of()),
        PayloadValues.fitted(items(), null));
  }

  @Test
  void theNumbersInsideBecomeTheTypeOfTheRun() {
    assertEquals(new Fitted(List.of(itemOf("caixa-c", 3.0)), List.of()),
        PayloadValues.fitted(items(), List.of(itemOf("caixa-c", 3))));
  }

  @Test
  void theItemThatDoesNotFitTakesTheWholeListOut() {
    assertEquals(new Fitted(null, List.of("itens[1]")),
        PayloadValues.fitted(items(),
            List.of(itemOf("caixa-c", 3), "caixa-d")));
    assertEquals(new Fitted(null, List.of("etiquetas[1]")), PayloadValues
        .fitted(texts("etiquetas", "Etiquetas"), Arrays.asList("a", null)));
  }

  @Test
  void theFieldOfAnItemThatDoesNotFitOnlyLeavesTheItem() {
    assertEquals(
        new Fitted(List.of(Map.of("sku", "caixa-c")),
            List.of("itens[0].quantidade")),
        PayloadValues.fitted(items(), List.of(itemOf("caixa-c", "três"))));
  }

  @Test
  void theMisfitsOfALongListAreShortened() {
    List<Object> written = new ArrayList<>();
    for (int index = 0; index < 13; index++) {
      written.add(itemOf("caixa-c", "três"));
    }

    List<String> misfits = PayloadValues.fitted(items(), written).misfits();

    assertEquals(11, misfits.size());
    assertEquals("itens[9].quantidade", misfits.get(9));
    assertEquals("e mais 3", misfits.getLast());
  }

  @Test
  void theKeptValueDoesNotChangeWithTheReceivedOne() {
    List<Object> written = new ArrayList<>(List.of("a"));

    Object kept = PayloadValues.fitted(texts("etiquetas", ""), written).value();
    written.add("b");

    assertEquals(List.of("a"), kept);
    List<?> list = (List<?>) kept;
    assertThrows(UnsupportedOperationException.class, list::removeFirst);
  }

  @Test
  void theStructureStopsWhereItIsDeclared() {
    ItemField order = object("pedido", "Pedido",
        objects("lotes", "Lotes", text("codigo", ""),
            objects("caixas", "", number("peso", ""))));

    Object kept = PayloadValues.fitted(order,
        Map.of("lotes", List.of(Map.of("codigo", "L1", "caixas",
            List.of(Map.of("peso", 2, "cor", "azul"))))))
        .value();

    assertEquals(Map.of("lotes", List.of(Map.of("codigo", "L1", "caixas",
        List.of(Map.of("peso", 2.0))))), kept);
    assertNull(PayloadValues.fitted(number("peso", ""), "dois").value());
  }
}
