package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Conduz uma execução nos testes: inicia, aplica acontecimentos e guarda o
 * estado e os efeitos do último passo.
 */
public final class RunDriver {

  private final Interpreter interpreter;
  private final RunLevel plan;
  private RunState state;
  private List<RunEffect> effects;

  private RunDriver(RunLevel plan, ExpressionEngine expressions) {
    this.interpreter = new Interpreter(expressions);
    this.plan = plan;
    InterpreterResult started = interpreter.start(plan);
    accept(started);
  }

  private RunDriver(RunLevel plan, StartPoint point,
      ExpressionEngine expressions) {
    this.interpreter = new Interpreter(expressions);
    this.plan = plan;
    accept(interpreter.start(plan, point));
  }

  /** A execução iniciada no ponto escolhido, com o resultado das expressões. */
  public static RunDriver startedAt(RunLevel plan, StartPoint point,
      ExpressionEngine expressions) {
    return new RunDriver(plan, point, expressions);
  }

  /** A execução do desenho iniciada no ponto escolhido. */
  public static RunDriver startedAt(Graph graph, StartPoint point) {
    return startedAt(RunGraphs.plan(graph), point, new ScriptedExpressions());
  }

  /** A recusa do início no ponto dado. */
  public static RunRefusal refusedStart(Graph graph, StartPoint point) {
    return refusalOf(new Interpreter(new ScriptedExpressions())
        .start(RunGraphs.plan(graph), point));
  }

  private RunDriver(Graph graph, ExpressionEngine expressions) {
    this(RunGraphs.plan(graph), expressions);
  }

  public static RunDriver started(Graph graph) {
    return new RunDriver(graph, new ScriptedExpressions());
  }

  /**
   * A execução como o workflow a compila, com o subprocesso que chama uma
   * versão publicada executado como execução filha.
   */
  public static RunDriver startedWithChildRuns(Graph graph,
      ExpressionEngine expressions) {
    return new RunDriver(RunLevel.withChildRuns(graph, PublishedGraphs.none(),
        Semantics.CURRENT), expressions);
  }

  public static RunDriver started(Graph graph, ExpressionEngine expressions) {
    return new RunDriver(graph, expressions);
  }

  /** A execução do plano já compilado, como o de uma semântica antiga. */
  public static RunDriver started(RunLevel plan) {
    return new RunDriver(plan, new ScriptedExpressions());
  }

  /** A execução do plano já compilado, com o resultado das expressões. */
  public static RunDriver started(RunLevel plan,
      ExpressionEngine expressions) {
    return new RunDriver(plan, expressions);
  }

  private RunDriver(RunLevel plan, ResumeEntry entry) {
    this.interpreter = new Interpreter(new ScriptedExpressions());
    this.plan = plan;
    accept(interpreter.resume(plan, entry));
  }

  /** A execução retomada numa etapa de espera, como a migração a começa. */
  public static RunDriver resumed(RunLevel plan, ResumeEntry entry) {
    return new RunDriver(plan, entry);
  }

  public RunDriver apply(RunEvent event) {
    accept(interpreter.apply(plan, state, event));
    return this;
  }

  /** Entrega à execução inteira um sinal lançado fora dela. */
  public RunDriver receive(RunSignal signal) {
    accept(interpreter.receive(plan, state, signal));
    return this;
  }

  /** Grava o começo dos relógios do último passo, como quem executa faz. */
  public RunDriver clocksStartedAt(Instant now) {
    state = state.clocksStartedAt(now);
    return this;
  }

  public RunRefusal refuse(RunEvent event) {
    return refusalOf(interpreter.apply(plan, state, event));
  }

  public RunRefusal refuse(RunSignal signal) {
    return refusalOf(interpreter.receive(plan, state, signal));
  }

  private static RunRefusal refusalOf(InterpreterResult result) {
    return assertInstanceOf(InterpreterResult.Refused.class, result)
        .refusal();
  }

  public RunState state() {
    return state;
  }

  public RunLevel plan() {
    return plan;
  }

  public List<RunEffect> effects() {
    return effects;
  }

  public <T extends RunEffect> T effect(Class<T> type) {
    for (RunEffect effect : effects) {
      if (type.isInstance(effect)) {
        return type.cast(effect);
      }
    }
    throw new AssertionError("sem " + type.getSimpleName() + " em " + effects);
  }

  /** As esperas de mensagem da execução neste ponto. */
  public List<RunMessageWait> messageWaits() {
    return RunMessageWaits.of(plan, state);
  }

  /** Os endereços das fichas, na ordem em que pararam. */
  public List<String> refs() {
    List<String> refs = new ArrayList<>();
    for (RunToken token : state.tokens()) {
      refs.add(token.ref());
    }
    return refs;
  }

  public Map<String, Object> values(String ref) {
    return state.data().get(ref).values();
  }

  public void assertFinishedWith(String outcomeLabel) {
    assertEquals(RunState.Status.COMPLETED, state.status());
    assertEquals(outcomeLabel, state.outcome().label());
  }

  public static RunEvent complete(String step) {
    return new RunEvent.Complete(step, null, Map.of(), null);
  }

  public static RunEvent complete(String step, Map<String, Object> values) {
    return new RunEvent.Complete(step, null, values, null);
  }

  public static RunEvent choose(String step, String... exits) {
    return new RunEvent.Choose(step, null, List.of(exits), Map.of(), null);
  }

  public static RunEvent raise(String step, String exception) {
    return new RunEvent.Raise(step, null, exception, null);
  }

  private void accept(InterpreterResult result) {
    InterpreterResult.Accepted accepted = assertInstanceOf(
        InterpreterResult.Accepted.class, result);
    state = accepted.state();
    effects = accepted.effects();
  }
}
