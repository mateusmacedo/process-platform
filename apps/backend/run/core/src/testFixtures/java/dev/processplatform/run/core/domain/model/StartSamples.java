package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.StartSchedule;

/**
 * Um vínculo por evento do processo de compras e os Inícios dele; a definição
 * de cada um tem o id {@code def-<nó>}.
 */
public final class StartSamples {

  public static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  public static final BoardId BOARD = new BoardId("b-1");
  public static final BindingRef BINDING = new BindingRef("k-buy", 3);
  public static final ProcessRef PROCESS = new ProcessRef("p-buy", 2);
  public static final String PROCESS_NAME = "Compras";
  public static final Instant ACTIVATED = Instant.parse("2026-12-10T12:00:00Z");

  private StartSamples() {
  }

  /** O Início pelo ciclo, contado de {@link #ACTIVATED}. */
  public static StartSubscription byCycle(String node, String cycle) {
    return timed(node, new StartSchedule(null, cycle, null));
  }

  public static StartSubscription byDate(String node, String date) {
    return timed(node, new StartSchedule(date, null, null));
  }

  public static StartSubscription timed(String node, StartSchedule schedule) {
    return new StartSubscription(node, "Início " + node,
        EventDefinition.Type.TIMER, "def-" + node, Optional.empty(),
        Optional.of(new StartClock(schedule, ACTIVATED)), Optional.empty());
  }

  /** O Início por tempo que não pôde ser calculado. */
  public static StartSubscription broken(String node, String problem) {
    return new StartSubscription(node, "Início " + node,
        EventDefinition.Type.TIMER, "def-" + node, Optional.empty(),
        Optional.empty(), Optional.of(problem));
  }

  public static StartSubscription bySignal(String node, String signalName) {
    return named(node, EventDefinition.Type.SIGNAL, signalName);
  }

  public static StartSubscription byMessage(String node, String messageName) {
    return named(node, EventDefinition.Type.MESSAGE, messageName);
  }

  private static StartSubscription named(String node,
      EventDefinition.Type trigger, String eventName) {
    return new StartSubscription(node, "Início " + node, trigger,
        "def-" + node, Optional.of(eventName), Optional.empty(),
        Optional.empty());
  }

  public static StartBinding binding(StartSubscription... starts) {
    return bindingOf(BINDING, starts);
  }

  public static StartBinding bindingOf(BindingRef binding,
      StartSubscription... starts) {
    return new StartBinding(WORKSPACE, BOARD, binding, PROCESS, PROCESS_NAME,
        ACTIVATED, List.of(starts));
  }

  /** O mesmo vínculo, no workspace dado. */
  public static StartBinding bindingIn(WorkspaceId workspace,
      StartSubscription... starts) {
    return new StartBinding(workspace, BOARD, BINDING, PROCESS, PROCESS_NAME,
        ACTIVATED, List.of(starts));
  }

  /** A ocorrência sem dados nem cadeia, no instante da ativação. */
  public static StartOccurrence occurrence(StartSubscription start,
      String cause) {
    return occurrence(start, cause, Map.of());
  }

  public static StartOccurrence occurrence(StartSubscription start,
      String cause, Map<String, Object> values) {
    return new StartOccurrence(binding(start), start, cause, ACTIVATED, values,
        CausalChain.person());
  }
}
