package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import dev.processplatform.process.graph.domain.model.ContractGraphs;
import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ErrorCaught;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.out.rest.ConnectionDocument;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * A etapa guiada pela operação de um contrato importado: o pedido leva a
 * operação resolvida do desenho, a resposta vira os dados da etapa e a falha
 * declarada chega à borda pelo código do erro.
 */
class InterpreterWorkflowOperationsTest {

  private static final String RUN = "r-1";
  private static final String BLOCK = "reservar";
  private static final ConnectionDocument STOCK = new ConnectionDocument(
      ContractGraphs.CONNECTION, "Estoque", "http",
      "https://estoque.example.com", 5, null, null, false, 60, List.of());

  /** A reserva pela operação, com a borda que captura a falta de saldo. */
  private static Graph reserving() {
    return ErrorGraphs.guarded(
        ContractGraphs.reserving(BLOCK, "codigo", "\"P-1\"", "quantidade",
            "2"),
        ErrorGraphs.catching("sem-saldo", BLOCK, ContractGraphs.OUT_OF_STOCK))
        .withDeclarations(ContractGraphs.declarations());
  }

  private static WorkflowRig rigOf(FakeActivityWorker worker) {
    WorkflowRig rig = WorkflowRig.withActivityWorker(reserving(),
        Semantics.CURRENT, worker);
    rig.activities().connection(STOCK);
    return rig;
  }

  private static <T extends EffectView> T effectOf(Class<T> type,
      Projection projection) {
    return projection.effects().stream().filter(type::isInstance)
        .map(type::cast).findFirst().orElseThrow();
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> memberOf(Map<String, Object> call,
      String member) {
    return (Map<String, Object>) call.get(member);
  }

  @Test
  void theOperationGoesInTheRequestAndItsAnswerBecomesTheDataOfTheStep() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.answer(Map.of("reserva", "R-7", "validade", "2026-12-31"),
        "HTTP 201");
    try (WorkflowRig rig = rigOf(worker)) {
      rig.start(RUN, List.of());
      rig.activities().nextProjection();
      Map<String, Object> call = worker.nextCall();
      Projection ended = rig.activities().nextProjection();

      Map<String, Object> operation = memberOf(call, "operation");
      assertEquals(Map.of("name", "http.operation", "version", 1),
          call.get("activity"));
      assertEquals("P-1", memberOf(call, "input").get("codigo"));
      assertEquals(ContractGraphs.RESERVE, operation.get("ref"));
      assertEquals("/produtos/{codigo}/reservas",
          memberOf(operation, "http").get("path"));
      assertFalse(operation.containsKey("soap"));
      assertEquals(Map.of("reserva", "R-7", "validade", "2026-12-31"),
          ended.steps().data().get(BLOCK).values());
      assertEquals("after", effectOf(StepOpened.class, ended).step());
    }
  }

  @Test
  void theErrorTheOperationDeclaresReachesTheBoundary() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.failPermanently(ContractGraphs.OUT_OF_STOCK_CODE,
        "O destino respondeu 409.");
    try (WorkflowRig rig = rigOf(worker)) {
      rig.start(RUN, List.of());
      rig.activities().nextProjection();
      Projection caught = rig.activities().nextProjection();

      assertEquals(
          new ErrorCaught(BLOCK, BLOCK, "sem-saldo", "sem-saldo",
              ContractGraphs.OUT_OF_STOCK_CODE, false),
          effectOf(ErrorCaught.class, caught));
      assertEquals("r-sem-saldo", effectOf(StepOpened.class, caught).step());
    }
  }

  @Test
  void aFailureTheOperationDoesNotDeclareStopsTheStepInAnIncident() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.failPermanently("http_client_error", "O destino respondeu 404.");
    try (WorkflowRig rig = rigOf(worker)) {
      rig.start(RUN, List.of());
      rig.activities().nextProjection();
      IncidentOpened incident = effectOf(IncidentOpened.class,
          rig.activities().nextProjection());

      assertEquals("activity-failed", incident.cause());
      assertEquals("http_client_error", incident.detail().code());
    }
  }

  @Test
  void anAnswerOutOfTheContractLeavesTheEffectUncertainWithTheFieldsToFill() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.loseTheAnswer("A resposta não segue o contrato da operação.");
    try (WorkflowRig rig = rigOf(worker)) {
      rig.start(RUN, List.of());
      rig.activities().nextProjection();
      IncidentOpened incident = effectOf(IncidentOpened.class,
          rig.activities().nextProjection());

      assertEquals("uncertain-effect", incident.cause());
      assertEquals(List.of("reserva", "validade"),
          incident.form().fields().stream().map(EffectView.FieldView::id)
              .toList());
    }
  }
}
