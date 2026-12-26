package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.TaskData;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.TaskBriefing;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FormView;
import dev.processplatform.run.worker.adapters.in.engine.TaskBriefView.DataFieldView;
import dev.processplatform.run.worker.adapters.in.engine.TaskBriefView.DataStepView;
import dev.processplatform.run.worker.adapters.in.engine.TaskBriefView.DataView;
import dev.processplatform.run.worker.adapters.in.engine.TaskBriefView.SubfieldView;

/** O que a pessoa lê na tarefa, da projeção para o núcleo do serviço. */
class TaskBriefingTranslationTest {

  private static TaskBriefing translated(TaskBriefView brief) {
    FormView form = new FormView("human-task", "complete", List.of(),
        List.of(), List.of(), Map.of(), null, null, brief);
    InterpreterEffect effect = EffectTranslation.effectsOf(
        List.of(new EffectView.StepOpened("token-1", "check", "Conferir",
            form, null, null)))
        .get(0);
    return assertInstanceOf(InterpreterEffect.StepOpened.class, effect).form()
        .briefing();
  }

  private static DataView orderView() {
    DataFieldView amount = new DataFieldView("f-amount", "Valor", "number",
        null, null, 1500.5);
    DataFieldView costs = new DataFieldView("f-costs", "Custos", "group",
        null, List.of(new SubfieldView("s-area", "Área", "text")),
        List.of(Map.of("s-area", "TI")));
    return new DataView(List.of(amount),
        List.of(new DataStepView("order", "Pedir", List.of(costs))), 2);
  }

  @Test
  void bringsThePresentation() {
    TaskBriefing briefing = translated(new TaskBriefView("Pedido 42", 1,
        "Confira o orçamento.", "Compra decidida", null));

    assertEquals(new TaskBriefing(Optional.of("Pedido 42"), Optional.of(1),
        Optional.of("Confira o orçamento."), Optional.of("Compra decidida"),
        TaskData.NONE, 0), briefing);
  }

  @Test
  void bringsTheProcessDataWithTheCountOfTheCutFields() {
    TaskBriefing briefing = translated(
        new TaskBriefView(null, null, null, null, orderView()));

    TaskData.Field amount = new TaskData.Field("f-amount", "Valor", "number",
        null, List.of(), 1500.5);
    TaskData.Field costs = new TaskData.Field("f-costs", "Custos", "group",
        null, List.of(new TaskData.Subfield("s-area", "Área", "text")),
        List.of(Map.of("s-area", "TI")));
    assertEquals(
        new TaskData(
            List.of(new TaskData.Step("order", "Pedir", List.of(costs))),
            List.of(amount)),
        briefing.data());
    assertEquals(2, briefing.omittedFields());
  }

  @Test
  void aProjectionRecordedBeforeItHasNothingElseToRead() {
    assertEquals(TaskBriefing.NONE, translated(null));
  }
}
