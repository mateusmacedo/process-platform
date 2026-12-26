package dev.processplatform.process.graph.domain.model;

/**
 * As voltas de um ciclo sem Laço (ADR 0041), contadas na Convergência em que a
 * volta entra: cada chegada é uma passagem, a primeira também, como no Laço, e
 * depois do máximo a ficha para ali até uma pessoa mandar repetir.
 */
final class RunTurns {

  private RunTurns() {
  }

  static void arrive(RunFlow flow, RunPlace place) {
    RunStep step = place.step();
    int pass = flow.passes(place.ref()) + 1;
    if (pass <= step.maxPasses()) {
      follow(flow, place, pass);
      return;
    }
    RunToken token = flow.rest(place, RunToken.State.FAILED);
    flow.addEffect(new RunEffect.CycleStopped(place.ref(), step.name(),
        token.id(), step.maxPasses()));
  }

  /** Uma pessoa manda repetir: o contador recomeça, e a ficha segue. */
  static InterpreterResult startOver(RunTarget target) {
    RunFlow flow = RunFlow.open(target.plan(), target.state(),
        target.expressions());
    String stopped = target.token().id();
    flow.removeTokens(token -> token.id().equals(stopped));
    follow(flow, target.place(), 1);
    return RunSettle.conclude(flow);
  }

  private static void follow(RunFlow flow, RunPlace place, int pass) {
    flow.resetInnerPasses(place);
    flow.countPasses(place.ref(), pass);
    flow.depart(place, place.step().firstExit());
  }
}
