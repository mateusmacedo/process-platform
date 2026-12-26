package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Optional;

import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.Outcome;
import dev.processplatform.run.core.domain.model.TerminatedScope;
import dev.processplatform.run.core.domain.model.Termination;

/**
 * Os efeitos de um Fim que encerra um nível na língua do {@code run-core}, a
 * parte do {@link EffectTranslation} que trata deles.
 */
final class EndTranslation {

  private EndTranslation() {
  }

  static InterpreterEffect effectOf(EffectView.EndView view) {
    return switch (view) {
      case EffectView.Finished finished -> finished(finished);
      case EffectView.ScopeTerminated terminated -> terminated(terminated);
    };
  }

  /** O Fim de término da vista, ou vazio quando ela não traz um. */
  static Optional<Termination> terminationOf(EffectView.TerminationView view) {
    return Optional.ofNullable(view)
        .map(end -> new Termination(end.step(), end.name()));
  }

  private static InterpreterEffect finished(EffectView.Finished view) {
    Outcome.Kind kind = EffectTranslation.byValue(Outcome.Kind.values(),
        Outcome.Kind::value, view.outcomeKind());
    return new InterpreterEffect.Finished(
        new Outcome(kind, view.outcomeLabel()),
        terminationOf(view.termination()));
  }

  private static InterpreterEffect terminated(
      EffectView.ScopeTerminated view) {
    Optional<TerminatedScope.Subprocess> subprocess = Optional
        .ofNullable(view.scope())
        .map(scope -> new TerminatedScope.Subprocess(scope, view.scopeName()));
    return new InterpreterEffect.ScopeTerminated(
        new Termination(view.step(), view.stepName()),
        new TerminatedScope(subprocess, view.cancelledSteps(),
            view.cancelledItems(), view.cancelledActivities(),
            view.droppedArrivals()));
  }
}
