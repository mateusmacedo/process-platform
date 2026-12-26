package dev.processplatform.run.persistence;

import java.util.List;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.TaskData;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunFact.TaskDispatched;
import dev.processplatform.run.core.domain.model.TaskBriefing;

/**
 * NOTE: o que a pessoa lê na tarefa além do formulário, nos campos opcionais
 * do {@code task.dispatched.v1}; o que falta fica fora do evento, e o da etapa
 * sem nada disso é o mesmo de antes deles.
 */
final class TaskBriefingBodies {

  private static final String INSTRUCTIONS = "instructions";
  private static final String EXPECTED_RESULT = "expectedResult";
  private static final String PROCESS_DATA = "processData";
  private static final List<String> ONLY_IN_THE_TASK = List.of(INSTRUCTIONS,
      EXPECTED_RESULT, PROCESS_DATA);

  private TaskBriefingBodies() {
  }

  static void write(ObjectNode body, TaskBriefing briefing) {
    briefing.subject().ifPresent(text -> body.put("subject", text));
    briefing.priority().ifPresent(value -> body.put("priority", value));
    briefing.instructions().ifPresent(text -> body.put(INSTRUCTIONS, text));
    briefing.expectedResult()
        .ifPresent(text -> body.put(EXPECTED_RESULT, text));
    if (briefing.hasData()) {
      data(body.putObject(PROCESS_DATA), briefing);
    }
  }

  /**
   * O corpo do fato na linha do tempo da execução.
   *
   * <p>
   * WHY: os dados do processo, as instruções e o resultado esperado ficam só
   * com a tarefa. A linha do tempo só precisa dizer que ela abriu, e os dados
   * ocupariam até 100 KB a mais na mesma transação e sairiam na rota dela.
   */
  static String forTimeline(RunFact fact) {
    String body = EventBodies.of(fact);
    if (!(fact instanceof TaskDispatched dispatched)
        || TaskBriefing.NONE.equals(dispatched.form().briefing())) {
      return body;
    }
    ObjectNode kept = JsonText.read(body, ObjectNode.class);
    kept.remove(ONLY_IN_THE_TASK);
    return JsonText.write(kept);
  }

  private static void data(ObjectNode target, TaskBriefing briefing) {
    TaskData data = briefing.data();
    ArrayNode inputs = target.putArray("inputs");
    data.inputs().forEach(input -> field(inputs.addObject(), input));
    ArrayNode steps = target.putArray("steps");
    for (TaskData.Step step : data.steps()) {
      ArrayNode fields = steps.addObject().put("step", step.step())
          .put("name", step.name()).putArray("fields");
      step.fields().forEach(left -> field(fields.addObject(), left));
    }
    if (briefing.omittedFields() > 0) {
      target.put("omittedFields", briefing.omittedFields());
    }
  }

  private static void field(ObjectNode target, TaskData.Field field) {
    described(target, field.id(), field.label(), field.type());
    if (field.itemType() != null) {
      target.put("itemType", field.itemType());
    }
    if (!field.fields().isEmpty()) {
      ArrayNode subfields = target.putArray("fields");
      for (TaskData.Subfield subfield : field.fields()) {
        described(subfields.addObject(), subfield.id(), subfield.label(),
            subfield.type());
      }
    }
    target.set("value", JsonText.tree(field.value()));
  }

  private static void described(ObjectNode target, String id, String label,
      String type) {
    target.put("id", id).put("label", label).put("type", type);
  }
}
