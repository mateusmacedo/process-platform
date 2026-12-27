package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;
import java.util.Map;

import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.model.ActivityBlocks;
import dev.processplatform.process.graph.domain.model.ActivityInput;
import dev.processplatform.process.graph.domain.model.Interpreter;
import dev.processplatform.process.graph.domain.model.InterpreterResult;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunOpenSteps;
import dev.processplatform.process.graph.domain.model.RunOutputs;
import dev.processplatform.process.graph.domain.model.RunSignal;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.StartPoint;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * O interpretador puro do grafo com a CEL (ADR 0029), como o workflow o usa:
 * começar, aplicar um acontecimento, receber um sinal difundido, ler as etapas
 * abertas, calcular a entrada da atividade de uma etapa e ler as saídas que a
 * execução oferece. Concentra num lugar só a semântica do grafo, e o workflow
 * fica com a orquestração do Temporal.
 *
 * <p>
 * INVARIANT: tudo aqui é puro e determinista (nada de relógio, aleatório ou
 * I/O), para o replay de um histórico gravado dar o mesmo resultado.
 */
final class RunInterpreter {

  private final ExpressionEngine expressions = new CelExpressionEngine();
  private final Interpreter interpreter = new Interpreter(expressions);

  InterpreterResult start(RunLevel plan) {
    return interpreter.start(plan);
  }

  InterpreterResult start(RunLevel plan, StartPoint point) {
    return interpreter.start(plan, point);
  }

  InterpreterResult resume(RunLevel plan, ResumeEntry entry) {
    return interpreter.resume(plan, entry);
  }

  InterpreterResult apply(RunLevel plan, RunState state, RunEvent event) {
    return interpreter.apply(plan, state, event);
  }

  InterpreterResult receive(RunLevel plan, RunState state, RunSignal signal) {
    return interpreter.receive(plan, state, signal);
  }

  List<RunOpenStep> openSteps(RunLevel plan, RunState state) {
    return RunOpenSteps.of(plan, state, expressions);
  }

  /**
   * A entrada da atividade da etapa aberta no endereço dado, calculada pelas
   * expressões do bloco (ADR 0044), com os problemas do que não se calcula.
   */
  ActivityInput activityInput(RunLevel plan, RunState state, String ref) {
    return ActivityBlocks.inputOf(plan, state, ref, expressions);
  }

  static Map<String, Map<String, Object>> offeredBy(RunLevel plan,
      RunState state) {
    return RunOutputs.offeredBy(plan, state);
  }
}
