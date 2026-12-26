package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestStructures.declaring;
import static dev.processplatform.process.core.domain.model.TestStructures.item;
import static dev.processplatform.process.core.domain.model.TestStructures.object;
import static dev.processplatform.process.core.domain.model.TestStructures.objects;
import static dev.processplatform.process.core.domain.model.TestStructures.text;
import static dev.processplatform.process.core.domain.model.TestStructures.texts;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ListField;

class CanonicalStructureTest {

  /**
   * O texto e o resumo são os de antes do objeto e da lista: a versão já
   * publicada com uma estrutura plana continua com o mesmo.
   */
  @Test
  void keepsTheHashOfAProcessPublishedWithAFlatStructure() {
    Graph graph = declaring(item("falha",
        ActivityField.of("motivo", "Motivo", ActivityField.Type.TEXT, true),
        ActivityField.of("quando", "", ActivityField.Type.DATE, false),
        ActivityField.choice("canal", "", false, List.of("web", "loja")),
        ActivityField.of("valor", "", ActivityField.Type.NUMBER, false),
        ActivityField.of("urgente", "", ActivityField.Type.BOOLEAN, false)));

    assertEquals("{\"declarations\":{\"errors\":[],\"eventDefinitions\":[],"
        + "\"itemDefinitions\":[{\"collection\":false,\"id\":\"falha\","
        + "\"kind\":\"information\",\"properties\":["
        + "{\"name\":\"motivo\",\"options\":[],\"required\":true,"
        + "\"title\":\"Motivo\",\"type\":\"text\"},"
        + "{\"name\":\"quando\",\"options\":[],\"required\":false,"
        + "\"title\":\"\",\"type\":\"date\"},"
        + "{\"name\":\"canal\",\"options\":[\"web\",\"loja\"],"
        + "\"required\":false,\"title\":\"\",\"type\":\"choice\"},"
        + "{\"name\":\"valor\",\"options\":[],\"required\":false,"
        + "\"title\":\"\",\"type\":\"number\"},"
        + "{\"name\":\"urgente\",\"options\":[],\"required\":false,"
        + "\"title\":\"\",\"type\":\"checkbox\"}]}]},"
        + "\"edges\":[],\"format\":1,\"lanes\":[],\"nodes\":[]}",
        CanonicalGraph.text(graph));
    assertEquals(
        "11b791efbb23fd3a9fb5ae03801f3c331eb7efa393335494ce223d9b13a67ae3",
        GraphHash.of(graph).value());
  }

  @Test
  void writesTheObjectAndTheListWithTheFieldsInside() {
    String text = CanonicalStructure
        .fields(List.of(object("endereco", text("rua")),
            objects("itens", text("sku")), texts("notas")));

    assertEquals("[{\"fields\":[{\"name\":\"rua\",\"options\":[],"
        + "\"required\":false,\"title\":\"\",\"type\":\"text\"}],"
        + "\"name\":\"endereco\",\"required\":false,\"title\":\"\","
        + "\"type\":\"object\"},"
        + "{\"item\":{\"fields\":[{\"name\":\"sku\",\"options\":[],"
        + "\"required\":false,\"title\":\"\",\"type\":\"text\"}],"
        + "\"type\":\"object\"},\"name\":\"itens\",\"required\":false,"
        + "\"title\":\"\",\"type\":\"list\"},"
        + "{\"item\":{\"options\":[],\"type\":\"text\"},\"name\":\"notas\","
        + "\"required\":false,\"title\":\"\",\"type\":\"list\"}]", text);
  }

  @Test
  void hashesEachChangeInsideTheStructureToAnotherValue() {
    ListField choices = new ListField("a", "", false,
        new ListField.SimpleItem(ActivityField.Type.CHOICE, List.of("x")));
    List<ItemField> variations = List.of(text("a"), object("a", text("b")),
        object("a", text("c")), object("a", object("b", text("c"))),
        objects("a", text("b")), objects("a", text("c")), texts("a"),
        choices);

    Set<String> hashes = new HashSet<>();
    for (ItemField field : variations) {
      hashes.add(GraphHash.of(declaring(item("i", field))).value());
    }

    assertEquals(variations.size(), hashes.size());
  }
}
