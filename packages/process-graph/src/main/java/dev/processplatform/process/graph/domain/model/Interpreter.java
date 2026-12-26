package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * A semântica de execução dos tipos de nó (ADR 0039), na mesma regra do
 * motor do navegador: dado o estado e um acontecimento, devolve o estado
 * seguinte e os efeitos, ou a recusa. Função pura: sem I/O, sem relógio e
 * sem número aleatório, para rodar igual na simulação e no workflow.
 */
public final class Interpreter {

  private final ExpressionEngine expressions;

  public Interpreter(ExpressionEngine expressions) {
    this.expressions = Objects.requireNonNull(expressions, "expressions");
  }

  /** Inicia a execução no único Início sem gatilho do processo. */
  public InterpreterResult start(RunLevel plan) {
    return start(plan, StartPoint.unchosen());
  }

  /**
   * Inicia a execução no ponto dado: a ficha sai do Início escolhido, uma por
   * saída, e atravessa os passos automáticos até as etapas que pedem ação.
   * Recusa o Início que não existe, o que não espera aquele evento e a falta de
   * escolha quando há mais de um sem gatilho.
   */
  public InterpreterResult start(RunLevel plan, StartPoint point) {
    return RunStarts.begin(plan, point, expressions);
  }

  /**
   * Retoma a execução numa etapa de espera, sem passar pelo Início: a ficha
   * reabre na etapa de destino com o id que a execução anterior usava, e o
   * estado é o que a entrada traz. Emite só a abertura da etapa, sem o
   * início do processo, e recusa quando a etapa não pode receber a retomada.
   */
  public InterpreterResult resume(RunLevel plan, ResumeEntry entry) {
    RunPlace place = RunPlace.locate(plan, entry.step());
    if (place == null) {
      return refused(RunRefusal.UNKNOWN_STEP);
    }
    RunRefusal refusal = RunResume.refusal(plan, place, entry);
    if (refusal != null) {
      return refused(refusal);
    }
    RunState state = new RunState(RunState.Status.RUNNING, List.of(),
        entry.nextToken(), entry.takenExits(), entry.data(), null, null,
        entry.passes(), Map.of(), entry.keys());
    RunFlow flow = RunFlow.open(plan, state, expressions);
    flow.clocks().resume(entry.boundaryDues());
    flow.stepClocks().resume(entry.dueAt());
    flow.reopen(place, entry.activationId());
    return RunSettle.conclude(flow);
  }

  /**
   * Aplica um acontecimento à execução e atravessa os passos automáticos que
   * ele libera. O estado recebido não muda.
   */
  public InterpreterResult apply(RunLevel plan, RunState state,
      RunEvent event) {
    if (state.status() != RunState.Status.RUNNING) {
      return refused(RunRefusal.NOT_RUNNING);
    }
    RunPlace place = RunPlace.locate(plan, event.step());
    if (place == null) {
      return refused(RunRefusal.UNKNOWN_STEP);
    }
    RunToken token = tokenOf(state, event);
    if (token == null) {
      return refused(event.token() == null
          ? RunRefusal.NOT_ACTIONABLE
          : RunRefusal.UNKNOWN_TOKEN);
    }
    RunTarget target = new RunTarget(plan, state, token, place, expressions);
    return switch (event) {
      case RunEvent.Complete complete -> RunActions.complete(target,
          complete.values(), complete.note(), RunEffect.ResolvedBy.PERSON);
      case RunEvent.Choose choose -> RunActions.choose(target, choose.exits(),
          choose.values(), choose.note(), RunEffect.ResolvedBy.PERSON);
      case RunEvent.Raise raise -> RunActions.raise(target, raise.exception(),
          raise.note());
      case RunEvent.ActivityResult result -> RunSignals
          .activityResult(target, result.values());
      case RunEvent.ActivityFailed failed -> RunErrors.activityFailed(target,
          failed.code(), failed.values());
      case RunEvent.DeadlineReached deadline -> RunSignals.deadline(target,
          deadline.exception());
      case RunEvent.MessageReceived message -> RunMessageEvents
          .received(target, message);
      case RunEvent.Reopen reopen -> RunActions.reopen(target);
      case RunEvent.Skip skip -> RunActions.skip(target, skip.exits(),
          skip.note());
      case RunEvent.ChildFinished finished -> RunActions.childFinished(target,
          finished.offered(), finished.error());
      case RunEvent.ChildEscalated escalated -> RunEscalations
          .childEscalated(target, escalated.escalation());
      case RunEvent.SignalReceived received -> RunSignalEvents.received(target,
          new RunSignal(received.signal(), received.values()));
    };
  }

  /**
   * Entrega à execução inteira um sinal lançado fora dela, com a regra do que
   * ela mesma lança: todas as ativações à escuta naquele momento o recebem num
   * passo só. Sem nenhuma à escuta, recusa. O estado recebido não muda.
   *
   * <p>
   * WHY: é uma entrada à parte, e não um {@link RunEvent}, porque o sinal
   * difundido não tem etapa de destino; a ordem entre as ativações é regra do
   * interpretador, e quem chama não a escolhe.
   */
  public InterpreterResult receive(RunLevel plan, RunState state,
      RunSignal signal) {
    if (state.status() != RunState.Status.RUNNING) {
      return refused(RunRefusal.NOT_RUNNING);
    }
    return RunSignalEvents.receivedByRun(
        RunFlow.open(plan, state, expressions), signal);
  }

  /**
   * A ficha do acontecimento: a informada, se ainda está na etapa; sem ela,
   * a mais antiga da etapa que não espera numa junção ou, só havendo essa, a
   * que espera, para a ação ser recusada pelo motivo certo.
   */
  private static RunToken tokenOf(RunState state, RunEvent event) {
    if (event.token() != null) {
      return informedToken(state, event);
    }
    RunToken waiting = null;
    for (RunToken token : state.tokens()) {
      if (!token.ref().equals(event.step())) {
        continue;
      }
      if (token.state() != RunToken.State.WAITING) {
        return token;
      }
      if (waiting == null) {
        waiting = token;
      }
    }
    return waiting;
  }

  private static RunToken informedToken(RunState state, RunEvent event) {
    for (RunToken token : state.tokens()) {
      boolean same = token.id().equals(event.token())
          && token.ref().equals(event.step());
      if (same) {
        return token;
      }
    }
    return null;
  }

  private static InterpreterResult refused(RunRefusal refusal) {
    return new InterpreterResult.Refused(refusal);
  }
}
