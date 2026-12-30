package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.CLOCK;
import static dev.processplatform.process.core.application.service.Scenario.OTHER;
import static dev.processplatform.process.core.application.service.Scenario.WS;
import static dev.processplatform.process.core.application.service.Scenario.assertFails;
import static dev.processplatform.process.core.application.service.Scenario.await;
import static dev.processplatform.process.core.application.service.Scenario.failureOf;
import static dev.processplatform.process.graph.domain.model.TestActivities.HTTP_REQUEST;
import static dev.processplatform.process.graph.domain.model.TestActivities.block;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.DestinationPolicy;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.ValidationIssue;
import dev.processplatform.process.core.domain.model.VersionConnections;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.graph.domain.model.ContractGraphs;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.TestActivities;

/**
 * O índice de uso das conexões que a publicação grava (ADR 0044), com as
 * conexões que os blocos usam, conferidas no workspace, ou com as conexões
 * da versão fornecidas ao caso de uso.
 */
class ConnectionUsageTest {

  private final Scenario scenario = new Scenario();

  private PublishVersion.Command publication(ProcessSummary summary) {
    return new PublishVersion.Command(WS, summary.id(),
        summary.draftRevision().id(), Scenario.key("k-1", "hash-k-1"));
  }

  private Connection connection(String id, String name) {
    return connection(WS, id, name, "http", "https://api.example.com");
  }

  private Connection connection(WorkspaceId workspace, String id, String name,
      String type, String destination) {
    return await(new CreateConnection(scenario.grants, scenario.connections,
        scenario.secrets, CLOCK, () -> new ConnectionId(id),
        DestinationPolicy.STRICT, scenario.receipts)
        .execute(new CreateConnection.Command(workspace, name, type,
            destination, null, null, null, null, null, null, Scenario.key())));
  }

  private static Graph chain(Node... blocks) {
    List<Node> nodes = new ArrayList<>(List.of(node("s", NodeKind.START)));
    List<Edge> edges = new ArrayList<>();
    String previous = "s";
    for (Node block : blocks) {
      nodes.add(block);
      edges.add(link(previous, block.id()));
      previous = block.id();
    }
    nodes.add(end("e"));
    edges.add(link(previous, "e"));
    return graph(nodes, edges);
  }

  private static Node requestTo(String id, String connectionId) {
    return block(id, NodeKind.AUTOMATED_TASK, HTTP_REQUEST, connectionId,
        "method", "\"GET\"", "path", "\"/\"");
  }

  private static List<String> keysOf(List<ValidationIssue> issues) {
    return issues.stream().map(ValidationIssue::key).toList();
  }

  @Test
  void marksTheConnectionsOfTheVersionAsUsedSoTheyCannotBeRemoved() {
    Connection orders = connection("c-orders", "Pedidos");
    Connection unused = connection("c-unused", "Livre");
    ProcessSummary created = scenario.create("Admissão");

    await(scenario.publishVersion(graph -> Set.of(orders.id()))
        .execute(publication(created)));

    assertTrue(scenario.connections.isUsed(WS, orders.id()));
    assertEquals(List.of(Set.of(orders.id())),
        scenario.versions.publishedConnections());
    RemoveConnection remove = new RemoveConnection(scenario.grants,
        scenario.connections, scenario.secrets, scenario.receipts);
    assertEquals(ProcessError.Code.CONNECTION_IN_USE, failureOf(remove
        .execute(
            new RemoveConnection.Command(WS, orders.id(), orders.revision(),
                Scenario.key()))));
    await(remove.execute(
        new RemoveConnection.Command(WS, unused.id(), unused.revision(),
            Scenario.key())));
  }

  @Test
  void theConnectionOfACheckedFieldIsUsedSoItCannotBeRemoved() {
    Connection registry = connection("c-registry", "Cadastro");
    StepField checked = StepField.of("f", "CNPJ", StepField.TEXT)
        .withCheck(new FieldCheck(registry.id().value(), "/cnpj/{valor}",
            "CNPJ não encontrado.", null));
    Node form = node("t", NodeKind.TASK).with(NodeField.FIELDS,
        List.of(checked));
    ProcessSummary created = scenario.create("Cadastro", chain(form));

    await(scenario.publishVersion().execute(publication(created)));

    RemoveConnection remove = new RemoveConnection(scenario.grants,
        scenario.connections, scenario.secrets, scenario.receipts);
    assertEquals(ProcessError.Code.CONNECTION_IN_USE, failureOf(remove
        .execute(new RemoveConnection.Command(WS, registry.id(),
            registry.revision(), Scenario.key()))));
  }

  @Test
  void refusesThePublicationWhenAConnectionNoLongerExists() {
    ProcessSummary created = scenario.create("Admissão");

    assertEquals(ProcessError.Code.CONFLICT,
        failureOf(scenario
            .publishVersion(graph -> Set.of(new ConnectionId("c-gone")))
            .execute(publication(created))));
    assertEquals(0, scenario.definitions.get(WS, created.id()).definition()
        .latestVersion());
  }

  @Test
  void publishesWithoutConnectionsWhenNoBlockUsesOne() {
    ProcessSummary created = scenario.create("Admissão");

    await(scenario.publishVersion().execute(publication(created)));

    assertEquals(List.of(Set.of()), scenario.versions.publishedConnections());
    assertEquals(Set.of(),
        VersionConnections.of(Graphs.valid(), TestActivities.catalog()));
  }

  @Test
  void indexesTheConnectionsTheBlocksUseAlsoInAnInnerCanvas() {
    Connection erp = connection("c-erp", "ERP");
    Connection billing = connection("c-billing", "Cobrança");
    Node sub = node("p", NodeKind.SUBPROCESS).with(NodeField.PROCESS,
        around(requestTo("inner", billing.id().value())));
    ProcessSummary created = scenario.create("Pedido",
        chain(request("a"), sub));

    await(scenario.publishVersion().execute(publication(created)));

    assertEquals(List.of(Set.of(erp.id(), billing.id())),
        scenario.versions.publishedConnections());
    assertTrue(scenario.connections.isUsed(WS, erp.id()));
    assertTrue(scenario.connections.isUsed(WS, billing.id()));
    assertEquals(1, scenario.definitions.get(WS, created.id()).definition()
        .latestVersion());
  }

  @Test
  void readsTheConnectionOfAnEndPointWithoutMarkingItAsUsed() {
    Connection erp = connection("c-erp", "ERP");
    Connection stock = connection(ContractGraphs.CONNECTION, "Estoque");
    Graph drawing = chain(request("a"))
        .withDeclarations(ContractGraphs.declarations());
    ProcessSummary created = scenario.create("Reserva", drawing);
    ValidateProcess.Command validation = new ValidateProcess.Command(WS,
        created.id(), Scenario.document(drawing));

    assertEquals(List.of(), keysOf(
        await(scenario.validateProcess().execute(validation)).issues()));
    await(scenario.publishVersion().execute(publication(created)));
    assertEquals(List.of(Set.of(erp.id())),
        scenario.versions.publishedConnections());

    await(new RemoveConnection(scenario.grants, scenario.connections,
        scenario.secrets, scenario.receipts)
        .execute(new RemoveConnection.Command(WS, stock.id(),
            stock.revision(), Scenario.key())));
    assertEquals(
        List.of("endpoint-connection-unknown:" + ContractGraphs.END_POINT),
        keysOf(await(scenario.validateProcess().execute(validation))
            .issues()));
  }

  @Test
  void refusesTheBlocksThatCannotRunAndIndexesNothing() {
    connection("c-erp", "ERP");
    connection(WS, "c-mail", "Avisos", "email", "avisos@example.com");
    scenario.grants.allowAll(OTHER);
    connection(OTHER, "c-other", "De outro espaço", "http",
        "https://outro.example.com");
    Node withoutPath = block("f", NodeKind.AUTOMATED_TASK, HTTP_REQUEST,
        "c-erp", "method", "\"GET\"");
    ProcessSummary created = scenario.create("Pedido",
        chain(node("a", NodeKind.AUTOMATED_TASK), requestTo("b", "c-gone"),
            requestTo("c", "c-mail"), requestTo("d", "c-other"),
            withoutPath));

    ProcessError refused = assertFails(
        scenario.publishVersion().execute(publication(created)));

    assertEquals(ProcessError.Code.INVALID_GRAPH, refused.code());
    List<String> found = keysOf(refused.issues());
    for (String expected : List.of("activity-missing:a",
        "connection-missing:a", "connection-unknown:b",
        "connection-type-mismatch:c", "connection-unknown:d",
        "activity-input-missing:f:path")) {
      assertTrue(found.contains(expected), () -> expected + " em " + found);
    }
    assertEquals(List.of(), scenario.versions.publishedConnections());
    assertEquals(0, scenario.definitions.get(WS, created.id()).definition()
        .latestVersion());
  }

  @Test
  void showsTheConnectionProblemsOfAnInnerCanvasBeforePublishing() {
    connection("c-erp", "ERP");
    Graph inner = around(requestTo("inner", "c-gone"));
    Node sub = node("p", NodeKind.SUBPROCESS).with(NodeField.PROCESS, inner);
    Graph drawing = chain(request("a"), sub);
    ProcessSummary created = scenario.create("Pedido", drawing);

    ValidateProcess.Result result = await(scenario.validateProcess()
        .execute(new ValidateProcess.Command(WS, created.id(),
            Scenario.document(drawing))));

    assertEquals(List.of("inner-issues:p"), keysOf(result.issues()));
    assertEquals(List.of("p"), result.levels().get(0).path());
    assertEquals(List.of("connection-unknown:inner"),
        keysOf(result.levels().get(0).issues()));
  }
}
