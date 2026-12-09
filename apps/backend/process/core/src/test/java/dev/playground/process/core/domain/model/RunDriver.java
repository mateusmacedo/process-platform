package dev.playground.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import dev.playground.process.core.domain.port.out.ExpressionEngine;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Conduz uma execução nos testes: inicia, aplica acontecimentos e guarda o
 * estado e os efeitos do último passo.
 */
final class RunDriver {

  private final Interpreter interpreter;
  private final RunLevel plan;
  private RunState state;
  private List<RunEffect> effects;

  private RunDriver(Graph graph, ExpressionEngine expressions) {
    this.interpreter = new Interpreter(expressions);
    this.plan = RunGraphs.plan(graph);
    InterpreterResult started = interpreter.start(plan);
    accept(started);
  }

  static RunDriver started(Graph graph) {
    return new RunDriver(graph, new ScriptedExpressions());
  }

  static RunDriver started(Graph graph, ExpressionEngine expressions) {
    return new RunDriver(graph, expressions);
  }

  RunDriver apply(RunEvent event) {
    accept(interpreter.apply(plan, state, event));
    return this;
  }

  RunRefusal refuse(RunEvent event) {
    InterpreterResult result = interpreter.apply(plan, state, event);
    return assertInstanceOf(InterpreterResult.Refused.class, result)
        .refusal();
  }

  RunState state() {
    return state;
  }

  RunLevel plan() {
    return plan;
  }

  List<RunEffect> effects() {
    return effects;
  }

  <T extends RunEffect> T effect(Class<T> type) {
    for (RunEffect effect : effects) {
      if (type.isInstance(effect)) {
        return type.cast(effect);
      }
    }
    throw new AssertionError("sem " + type.getSimpleName() + " em " + effects);
  }

  /** Os endereços das fichas, na ordem em que pararam. */
  List<String> refs() {
    List<String> refs = new ArrayList<>();
    for (RunToken token : state.tokens()) {
      refs.add(token.ref());
    }
    return refs;
  }

  Map<String, Object> values(String ref) {
    return state.data().get(ref).values();
  }

  void assertFinishedWith(String outcomeLabel) {
    assertEquals(RunState.Status.COMPLETED, state.status());
    assertEquals(outcomeLabel, state.outcome().label());
  }

  static RunEvent complete(String step) {
    return new RunEvent.Complete(step, null, Map.of(), null);
  }

  static RunEvent complete(String step, Map<String, Object> values) {
    return new RunEvent.Complete(step, null, values, null);
  }

  static RunEvent choose(String step, String... exits) {
    return new RunEvent.Choose(step, null, List.of(exits), Map.of(), null);
  }

  static RunEvent raise(String step, String exception) {
    return new RunEvent.Raise(step, null, exception, null);
  }

  private void accept(InterpreterResult result) {
    InterpreterResult.Accepted accepted = assertInstanceOf(
        InterpreterResult.Accepted.class, result);
    state = accepted.state();
    effects = accepted.effects();
  }
}
