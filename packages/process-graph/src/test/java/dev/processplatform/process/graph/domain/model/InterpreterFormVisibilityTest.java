package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.choice;
import static dev.processplatform.process.graph.domain.model.RunGraphs.list;
import static dev.processplatform.process.graph.domain.model.RunGraphs.required;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

class InterpreterFormVisibilityTest {

  private static final String IS_COMPANY = "formulario.tipo == \"PJ\"";
  private static final StepField TYPE = choice("f1", "PF", "PJ")
      .withKey("tipo");
  private static final StepField DOCUMENT = required("f2", "text")
      .withKey("cnpj").withVisibleWhen(IS_COMPANY);

  private static ExpressionEngine engine() {
    return new ScriptedExpressions().computing(IS_COMPANY,
        scope -> new ExpressionEngine.Evaluated(
            "PJ".equals(scope.form().get("tipo"))));
  }

  @Test
  void completesWithoutTheHiddenRequiredFieldAndDropsItsValue() {
    RunDriver run = RunDriver.started(
        around(withFields(task("t"), TYPE, DOCUMENT)), engine());

    run.apply(complete("t", Map.of("f1", "PF", "f2", "11222333000181")));

    run.assertFinishedWith("Concluído");
    assertEquals(Map.of("tipo", "PF"), run.values("t"));
    assertEquals(List.of(new RunEffect.Entry("Campo f1", "PF")),
        run.effect(RunEffect.StepResolved.class).entries());
  }

  @Test
  void refusesToCompleteWithoutARequiredFieldThatTheRuleShows() {
    RunDriver run = RunDriver.started(
        around(withFields(task("t"), TYPE, DOCUMENT)), engine());

    RunRefusal refusal = run.refuse(complete("t", Map.of("f1", "PJ")));

    assertEquals("missing-fields", refusal.code());
    assertEquals("Preencha os campos obrigatórios: Campo f2.",
        refusal.message());
  }

  @Test
  void choosesAnExitWithoutTheHiddenRequiredField() {
    RunDriver run = RunDriver.started(around(
        withFields(node("ok", NodeKind.APPROVAL), TYPE, DOCUMENT)), engine());

    run.apply(new RunEvent.Choose("ok", null, List.of(Ports.APPROVED),
        Map.of("f1", "PF", "f2", "x"), null));

    assertEquals(Map.of("tipo", "PF"), run.values("ok"));
  }

  @Test
  void eachItemOfAForEachHidesItsOwnFields() {
    Node order = withFields(task("pedido"), list("itens", "text"));
    Node each = withFields(node("fe", NodeKind.FOR_EACH)
        .with(NodeField.SOURCE, "etapas.pedido.campo_itens"), TYPE, DOCUMENT);
    RunDriver run = RunDriver.started(
        graph(List.of(node("s", NodeKind.START), order, each, end("e")),
            List.of(link("s", "pedido"), link("pedido", "fe"),
                link("fe", "e"))),
        engine());

    run.apply(complete("pedido", Map.of("itens", List.of("a", "b"))))
        .apply(complete("fe", Map.of("f1", "PF", "f2", "x")))
        .apply(complete("fe", Map.of("f1", "PJ", "f2", "y")));

    assertEquals(Map.of("tipo", List.of("PF", "PJ"), "cnpj",
        Arrays.asList(null, "y")), run.values("fe"));
  }
}
