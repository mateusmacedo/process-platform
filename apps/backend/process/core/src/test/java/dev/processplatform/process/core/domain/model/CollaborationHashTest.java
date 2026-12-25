package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestCollaborations.at;
import static dev.processplatform.process.core.domain.model.TestCollaborations.declaring;
import static dev.processplatform.process.core.domain.model.TestCollaborations.flow;
import static dev.processplatform.process.core.domain.model.TestCollaborations.pool;
import static dev.processplatform.process.core.domain.model.TestCollaborations.store;
import static dev.processplatform.process.core.domain.model.TestCollaborations.supplier;
import static dev.processplatform.process.core.domain.model.TestCollaborations.using;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Collaboration;
import dev.processplatform.process.graph.domain.model.Documentation;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageFlow;
import dev.processplatform.process.graph.domain.model.Participant;

/** A colaboração na forma canônica e no resumo da versão. */
class CollaborationHashTest {

  @Test
  void writesTheCollaborationEvenWithoutAnotherDeclaration() {
    Graph graph = declaring(Graph.empty(),
        List.of(store(),
            Participant.of("p-forn", "Fornecedor", null)
                .withPartners(List.of("pe-1"), List.of("pr-1"))),
        MessageFlow.of("mf", "Pedido", at("p-loja", "t"),
            pool("p-forn")));

    assertEquals("{\"declarations\":{\"collaboration\":{\"id\":\"col\","
        + "\"messageFlows\":[{\"id\":\"mf\",\"name\":\"Pedido\","
        + "\"sourceRef\":{\"elementRef\":\"t\","
        + "\"participantRef\":\"p-loja\"},"
        + "\"targetRef\":{\"participantRef\":\"p-forn\"}}],"
        + "\"participants\":[{\"id\":\"p-loja\",\"name\":\"Loja\","
        + "\"partnerEntityRefs\":[],\"partnerRoleRefs\":[],"
        + "\"processRef\":{\"self\":true}},{\"id\":\"p-forn\","
        + "\"name\":\"Fornecedor\",\"partnerEntityRefs\":[\"pe-1\"],"
        + "\"partnerRoleRefs\":[\"pr-1\"]}]},\"errors\":[],"
        + "\"eventDefinitions\":[],\"itemDefinitions\":[]},"
        + "\"edges\":[],\"format\":1,\"lanes\":[],\"nodes\":[]}",
        CanonicalGraph.text(graph));
    assertEquals(
        "942af4a72f95db59d172ee88d62921a20a42db706bc76a95ddbf9334b9292801",
        GraphHash.of(graph).value());
  }

  @Test
  void writesTheVersionTheOutlineAndTheNameOfTheCollaboration() {
    Participant seller = using("p-vendas", "process-7", 2)
        .withOutline(false);
    Graph graph = declaring(Graph.empty(),
        new Collaboration("col", "Compra", List.of(seller), List.of(),
            List.of(new Documentation("Quem participa", null)), Map.of()));

    String text = CanonicalGraph.text(graph);

    assertContains(text, "\"collaboration\":{\"documentation\":"
        + "[{\"text\":\"Quem participa\",\"textFormat\":\"text/plain\"}],"
        + "\"id\":\"col\",\"messageFlows\":[],\"name\":\"Compra\",");
    assertContains(text, "\"name\":\"p-vendas\",\"outlined\":false,");
    assertContains(text, "\"processRef\":{\"definitionId\":\"process-7\","
        + "\"name\":\"Vender\",\"version\":2}}");
  }

  @Test
  void theHashChangesWithEachPartOfTheCollaboration() {
    Participant supplier = supplier();
    MessageFlow order = flow("mf",
        pool("p-loja"),
        pool("p-fornecedor"));
    MessageFlow turned = flow("mf",
        pool("p-fornecedor"),
        pool("p-loja"));
    Graph none = Graph.empty();

    Set<GraphHash> hashes = new HashSet<>(List.of(GraphHash.of(none),
        GraphHash.of(declaring(none, List.of(store()))),
        GraphHash.of(declaring(none,
            List.of(store(), supplier))),
        GraphHash.of(declaring(none,
            List.of(store(), supplier.withPartners(List.of("pe"), List.of())))),
        GraphHash.of(declaring(none,
            List.of(store(), supplier), order)),
        GraphHash.of(declaring(none,
            List.of(store(), supplier), turned))));

    assertEquals(6, hashes.size());
  }

  private static void assertContains(String text, String part) {
    assertTrue(text.contains(part), () -> "sem [" + part + "] em " + text);
  }
}
