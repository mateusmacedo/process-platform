package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.BranchView;

/**
 * O caminho que um evento abriu na forma que o workflow projeta: o Início por
 * onde a execução começou e a corrida do gateway baseado em eventos.
 */
final class RouteViews {

  /** Por que saiu a espera cujo evento não foi o primeiro. */
  static final String EVENT_RACE_LOST = "event_race_lost";

  private RouteViews() {
  }

  /** O Início usado; nada quando ninguém o escolheu. */
  static List<EffectView> started(RunEffect.ProcessStarted start) {
    if (start.step() == null) {
      return List.of();
    }
    String trigger = start.trigger() == null ? null : start.trigger().value();
    return List.of(new EffectView.StartTaken(start.step(),
        EffectViews.nameOr(start.name(), start.step()), trigger,
        start.eventName()));
  }

  /** A corrida decidida, com as esperas que perderam. */
  static List<EffectView> decided(RunEffect.EventRaceDecided race,
      List<RunEffect> effects) {
    List<BranchView> lost = race.lost().stream()
        .map(wait -> branch(wait.step(), wait.name())).toList();
    String trigger = triggerOf(race.winner(), effects).orElse(null);
    return List.of(new EffectView.EventRaceDecided(race.step(),
        EffectViews.nameOr(race.name(), race.step()),
        branch(race.winner(), race.winnerName()), trigger, lost));
  }

  /** Se a etapa saiu porque o evento de outro caminho aconteceu primeiro. */
  static boolean isLost(RunOpenStep step, List<RunEffect> effects) {
    for (RunEffect effect : effects) {
      if (effect instanceof RunEffect.EventRaceDecided race && race.lost()
          .stream().anyMatch(wait -> wait.token().equals(step.token()))) {
        return true;
      }
    }
    return false;
  }

  private static BranchView branch(String step, String name) {
    return new BranchView(step, EffectViews.nameOr(name, step));
  }

  /** O tipo do evento que ocorreu, pelo que resolveu a etapa no passo. */
  private static Optional<String> triggerOf(String winner,
      List<RunEffect> effects) {
    for (RunEffect effect : effects) {
      if (effect instanceof RunEffect.StepResolved resolved
          && winner.equals(resolved.step())) {
        return triggerOf(resolved.by()).map(EventDefinition.Type::value);
      }
    }
    return Optional.empty();
  }

  private static Optional<EventDefinition.Type> triggerOf(
      RunEffect.ResolvedBy by) {
    return switch (by) {
      case DEADLINE -> Optional.of(EventDefinition.Type.TIMER);
      case SIGNAL -> Optional.of(EventDefinition.Type.SIGNAL);
      case MESSAGE -> Optional.of(EventDefinition.Type.MESSAGE);
      case PERSON, ACTIVITY, ENGINE -> Optional.empty();
    };
  }
}
