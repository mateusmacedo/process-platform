package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Optional;

import dev.processplatform.run.core.domain.model.EventRace;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.StartTaken;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.BranchView;

/**
 * Os efeitos do caminho que um evento abriu na língua do {@code run-core}, a
 * parte do {@link EffectTranslation} que trata deles.
 */
final class RouteTranslation {

  private RouteTranslation() {
  }

  static InterpreterEffect effectOf(EffectView.RouteView view) {
    return switch (view) {
      case EffectView.StartTaken(var step, var stepName, var trigger, var eventName) ->
        new InterpreterEffect.RunStartTaken(new StartTaken(step, stepName,
            Optional.ofNullable(trigger), Optional.ofNullable(eventName)));
      case EffectView.InputsReceived(var names) ->
        new InterpreterEffect.InputsReceived(names);
      case EffectView.EventRaceDecided(var step, var stepName, var winner, var trigger, var lost) ->
        new InterpreterEffect.EventRaceDecided(
            new EventRace(new EventRace.Branch(step, stepName),
                branchOf(winner), Optional.ofNullable(trigger),
                lost.stream().map(RouteTranslation::branchOf).toList()));
    };
  }

  private static EventRace.Branch branchOf(BranchView view) {
    return new EventRace.Branch(view.step(), view.name());
  }
}
