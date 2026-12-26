package dev.processplatform.process.graph.domain.model;

import java.util.List;

/**
 * Os passos automáticos de um avanço, como o {@code engine-settle.ts} do
 * painel: cada ficha a caminho chega à etapa e segue sozinha até parar numa
 * que pede ação, numa junção ou num subprocesso; com todas paradas, encerra o
 * subprocesso que ficou sem ficha dentro ou dispara uma junção.
 */
final class RunSettle {

  /**
   * Máximo de passos automáticos num avanço; passar disso indica um laço sem
   * etapa que espere uma ação.
   */
  static final int AUTOMATIC_STEP_LIMIT = 1000;

  private RunSettle() {
  }

  /** Fecha o avanço: os passos automáticos e o estado novo, ou a recusa. */
  static InterpreterResult conclude(RunFlow flow) {
    if (!settle(flow)) {
      return new InterpreterResult.Refused(RunRefusal.ENDLESS_LOOP);
    }
    RunState state = flow.close();
    return new InterpreterResult.Accepted(state, flow.effects());
  }

  /** {@code false} quando o limite de passos acaba antes de tudo parar. */
  private static boolean settle(RunFlow flow) {
    for (int passes = 0; passes <= AUTOMATIC_STEP_LIMIT; passes++) {
      if (!advanceOnce(flow)) {
        return true;
      }
    }
    return false;
  }

  /** Um passo automático; {@code false} quando não há mais nada a mover. */
  private static boolean advanceOnce(RunFlow flow) {
    if (flow.hasPending()) {
      RunPlace place = flow.nextArrival();
      if (place != null) {
        arrive(flow, place);
      }
      return true;
    }
    FinishedScope scope = finishedScope(flow);
    if (scope != null) {
      leaveScope(flow, scope);
      return true;
    }
    RunPlace join = RunJoins.joinToFire(flow.plan(), flow.tokens());
    if (join != null) {
      fireJoin(flow, join);
      return true;
    }
    return false;
  }

  /**
   * A chegada de uma ficha à etapa: o caminho termina, a ficha para ali ou
   * segue adiante sozinha.
   */
  private static void arrive(RunFlow flow, RunPlace place) {
    RunStep step = place.step();
    flow.reachMilestone(place);
    RunMessageEvents.sendAt(flow, place);
    RunSignalEvents.throwAt(flow, place);
    boolean interrupted = !step.escalations().isEmpty() && RunEscalations
        .throwAt(flow, place, !step.thrown().isEmpty());
    if (interrupted) {
      return;
    }
    if (step.kind() == NodeKind.END) {
      reachEnd(flow, place);
      return;
    }
    RunPlace entry = place.innerStart();
    if (entry != null) {
      enter(flow, place, entry);
      return;
    }
    if (step.isJoin()) {
      flow.rest(place, RunToken.State.WAITING);
      return;
    }
    if (step.isLoop()) {
      passLoop(flow, place);
      return;
    }
    if (step.closesCycle()) {
      RunTurns.arrive(flow, place);
      return;
    }
    if (step.isForEach()) {
      RunCollections.start(flow, place);
      return;
    }
    if (step.repeats()) {
      RunRepetitions.start(flow, place);
      return;
    }
    if (step.runsAsChild()) {
      awaitChild(flow, place);
      return;
    }
    if (step.isScript()) {
      RunScripts.run(flow, place);
      return;
    }
    RunStep.Resolution resolution = step.resolution();
    if (resolution == null) {
      passThrough(flow, place);
      return;
    }
    stopAt(flow, place, resolution);
  }

  /**
   * O caminho termina no Fim, depois do que ele envia e lança.
   *
   * <p>
   * WHY: o término vem depois das mensagens, dos sinais e das escalações, que
   * ainda saem, e antes do erro, que é crítico e faz o nível de fora tratar a
   * falha.
   */
  private static void reachEnd(RunFlow flow, RunPlace place) {
    RunStep step = place.step();
    if (step.flowEvent().terminates()) {
      RunTermination.at(flow, place);
    }
    if (!step.thrown().isEmpty()) {
      RunErrors.throwAtEnd(flow, place);
      return;
    }
    RunStep.Outcome outcome = step.outcome();
    flow.endPath(place, outcome == null ? RunStep.Outcome.COMPLETED : outcome);
  }

  /**
   * Conta a passagem pelo Laço e segue por "Repetir" até o máximo; na
   * passagem seguinte, segue por "Limite atingido" e o contador volta a zero.
   * Em qualquer passagem, o que conta voltas dentro do ciclo dele também volta
   * a zero (ADR 0041).
   */
  private static void passLoop(RunFlow flow, RunPlace place) {
    RunStep step = place.step();
    int pass = flow.passes(place.ref()) + 1;
    boolean exhausted = pass > step.maxPasses();
    flow.resetInnerPasses(place);
    if (exhausted) {
      flow.resetPasses(place.ref());
    } else {
      flow.countPasses(place.ref(), pass);
    }
    flow.addEffect(new RunEffect.LoopPassed(place.ref(), step.name(), pass,
        step.maxPasses(), exhausted));
    String exitId = exhausted ? Ports.EXHAUSTED : Ports.NEXT;
    flow.depart(place, step.exit(exitId));
  }

  /**
   * O subprocesso que executa a versão chamada como execução filha: calcula
   * as entradas com os dados de fora, como o embutido, e a ficha para na
   * etapa até a filha terminar (ADR 0043).
   */
  private static void awaitChild(RunFlow flow, RunPlace place) {
    RunRules.enterWithInputs(flow, place);
    flow.open(place);
  }

  private static void enter(RunFlow flow, RunPlace place, RunPlace entry) {
    RunRules.enterWithInputs(flow, place);
    flow.rest(place, RunToken.State.SCOPE);
    flow.arrive(entry);
  }

  /**
   * WHY: escolha sem nenhuma saída para escolher prenderia a ficha para
   * sempre; o caminho termina ali.
   */
  private static void stopAt(RunFlow flow, RunPlace place,
      RunStep.Resolution resolution) {
    boolean nothingToChoose = resolution == RunStep.Resolution.CHOOSE
        && place.step().choices().isEmpty();
    if (nothingToChoose) {
      flow.depart(place, null);
      return;
    }
    if (!RunRules.decideByRule(flow, place)) {
      flow.open(place);
    }
  }

  /**
   * Atravessa a etapa automática: a abertura paralela, o Início e a decisão por
   * evento seguem por todas as saídas; as demais, pela primeira.
   */
  private static void passThrough(RunFlow flow, RunPlace place) {
    RunStep step = place.step();
    if (step.exits().isEmpty()) {
      flow.depart(place, null);
      return;
    }
    List<RunStep.Exit> ways = RunForks.leavesByEveryExit(step)
        ? step.exits()
        : List.of(step.firstExit());
    for (RunStep.Exit way : ways) {
      flow.depart(place, way);
    }
  }

  /** A ficha de escopo de um subprocesso sem ficha dentro e onde ela está. */
  private record FinishedScope(RunToken token, RunPlace place) {
  }

  /** O subprocesso que ficou sem ficha dentro, já localizado no plano. */
  private static FinishedScope finishedScope(RunFlow flow) {
    List<RunToken> tokens = flow.tokens();
    for (RunToken token : tokens) {
      boolean finished = token.state() == RunToken.State.SCOPE
          && !hasTokenWithin(tokens, token.ref());
      RunPlace place = finished
          ? RunPlace.locate(flow.plan(), token.ref())
          : null;
      if (place != null) {
        return new FinishedScope(token, place);
      }
    }
    return null;
  }

  private static boolean hasTokenWithin(List<RunToken> tokens,
      String scope) {
    for (RunToken token : tokens) {
      if (RunRefs.isWithin(token.ref(), scope)) {
        return true;
      }
    }
    return false;
  }

  private static void leaveScope(RunFlow flow, FinishedScope scope) {
    RunPlace place = scope.place();
    String scopeTokenId = scope.token().id();
    flow.removeTokens(token -> token.id().equals(scopeTokenId));
    RunRules.leaveWithOutputs(flow, place);
    flow.depart(place, place.step().firstExit());
  }

  /** Dispara a junção: as fichas em espera viram uma, que segue adiante. */
  private static void fireJoin(RunFlow flow, RunPlace join) {
    flow.removeTokens(token -> token.ref().equals(join.ref()));
    flow.depart(join, join.step().firstExit());
  }
}
