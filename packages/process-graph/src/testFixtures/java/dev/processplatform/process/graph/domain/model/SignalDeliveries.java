package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

/**
 * As duas origens do sinal {@link SignalGraphs#STOP} no mesmo desenho: lançado
 * pela própria execução e recebido de fora.
 */
public final class SignalDeliveries {

  private static final String THROWING_TASK = "t1";

  /** O ramo que lança o sinal quando a tarefa dele termina. */
  public static final List<Node> THROWER = List.of(
      RunGraphs.task(THROWING_TASK),
      SignalGraphs.throwing("x", NodeKind.END, "parada"));

  private SignalDeliveries() {
  }

  /**
   * Confere que o desenho com o {@link #THROWER} para nas etapas esperadas,
   * pelas mesmas capturas, nas duas origens, e devolve a execução que recebeu
   * o sinal de fora.
   */
  public static RunDriver assertSameDelivery(Graph drawn,
      List<String> expectedSteps) {
    RunDriver thrower = RunDriver.started(drawn)
        .apply(RunDriver.complete(THROWING_TASK));
    RunDriver receiver = RunDriver.started(drawn)
        .receive(new RunSignal(SignalGraphs.STOP, Map.of()));

    assertEquals(expectedSteps, stepsBesideTheThrower(thrower));
    assertEquals(expectedSteps, stepsBesideTheThrower(receiver));
    assertEquals(captures(thrower), captures(receiver));
    return receiver;
  }

  /** As capturas do sinal no último passo, na ordem: as bordas e as esperas. */
  public static List<RunEffect> captures(RunDriver run) {
    return run.effects().stream().filter(SignalDeliveries::isCapture)
        .toList();
  }

  private static boolean isCapture(RunEffect effect) {
    return switch (effect) {
      case RunEffect.SignalCaught caught -> true;
      case RunEffect.StepResolved resolved ->
        resolved.by() == RunEffect.ResolvedBy.SIGNAL;
      default -> false;
    };
  }

  private static List<String> stepsBesideTheThrower(RunDriver run) {
    return run.refs().stream().filter(ref -> !ref.equals(THROWING_TASK))
        .toList();
  }
}
