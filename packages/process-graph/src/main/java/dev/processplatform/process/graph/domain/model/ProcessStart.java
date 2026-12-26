package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Um Início do processo principal e o que o dispara (BPMN 10.4.2), como quem
 * liga um processo ou inscreve os eventos dele precisa saber.
 *
 * <p>
 * NOTE: no Início sem gatilho, {@code trigger} e {@code definition} faltam
 * ({@code null}). {@code eventName} é o nome da mensagem ou do sinal, e falta no
 * rascunho que não o diz; {@code timer} é a definição do Início por tempo
 * ({@link StartSchedule}).
 */
public record ProcessStart(String node, String name,
    EventDefinition.Type trigger, String definition, String eventName,
    EventDefinition.TimerDefinition timer) {

  public ProcessStart {
    Objects.requireNonNull(node, "node");
    Objects.requireNonNull(name, "name");
  }

  /** Os Inícios do processo, na ordem do desenho. */
  public static List<ProcessStart> of(Graph process) {
    List<ProcessStart> starts = new ArrayList<>();
    for (Node node : process.nodes()) {
      if (node.kind() == NodeKind.START) {
        starts.add(of(node, process.declarations()));
      }
    }
    return starts;
  }

  /** A pessoa, o vínculo e a chamada começam por ele. */
  public boolean isPlain() {
    return trigger == null;
  }

  private static ProcessStart of(Node start, Declarations declarations) {
    return EventDefinitions.of(start, declarations).stream().findFirst()
        .map(definition -> new ProcessStart(start.id(), start.name(),
            definition.type(), definition.id(),
            eventNameOf(definition, declarations),
            definition instanceof EventDefinition.TimerDefinition timer
                ? timer
                : null))
        .orElseGet(() -> new ProcessStart(start.id(), start.name(), null, null,
            null, null));
  }

  private static String eventNameOf(EventDefinition definition,
      Declarations declarations) {
    return declarations.messageOf(definition).map(MessageDeclaration::name)
        .or(() -> declarations.signalOf(definition)
            .map(SignalDeclaration::name))
        .map(RunStep::filled).orElse(null);
  }
}
