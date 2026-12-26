package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Instant;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.ArmedBoundary;
import dev.processplatform.run.core.domain.model.BoundaryFiring;
import dev.processplatform.run.core.domain.model.BoundaryRef;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ArmedBoundaryView;

/**
 * Os efeitos de evento de borda na língua do {@code run-core}, a parte do
 * {@link EffectTranslation} que trata deles.
 */
final class BoundaryTranslation {

  private BoundaryTranslation() {
  }

  static InterpreterEffect effectOf(EffectView.BoundaryView view) {
    return switch (view) {
      case EffectView.BoundariesArmed(var boundaries) ->
        new InterpreterEffect.BoundariesArmed(boundaries.stream()
            .map(BoundaryTranslation::armedOf).toList());
      case EffectView.BoundaryTriggered triggered -> triggered(triggered);
      case EffectView.ActivityCancelled cancelled -> cancelled(cancelled);
    };
  }

  private static ArmedBoundary armedOf(ArmedBoundaryView view) {
    return new ArmedBoundary(view.step(),
        Optional.ofNullable(view.activation()).map(ActivationId::new),
        new BoundaryRef(view.exception(), view.name(), view.trigger()),
        view.interrupting(),
        Optional.ofNullable(view.dueAt()).map(Instant::parse),
        Optional.ofNullable(view.cycle()).map(BoundaryCycleView::cycle));
  }

  private static InterpreterEffect triggered(
      EffectView.BoundaryTriggered view) {
    BoundaryRef boundary = new BoundaryRef(view.exception(),
        view.exceptionName(), view.trigger());
    BoundaryFiring firing = new BoundaryFiring(Instant.parse(view.dueAt()),
        Instant.parse(view.armedAt()), Instant.parse(view.firedAt()),
        Optional.ofNullable(view.occurrence()));
    return new InterpreterEffect.BoundaryTriggered(view.step(),
        view.stepName(), boundary, view.interrupting(), firing,
        view.cancelledItems());
  }

  /** NOTE: a projeção gravada antes das bordas não diz qual cancelou. */
  private static InterpreterEffect cancelled(
      EffectView.ActivityCancelled view) {
    Optional<BoundaryRef> boundary = Optional.ofNullable(view.exception())
        .map(id -> new BoundaryRef(id, view.exceptionName(), view.trigger()));
    return new InterpreterEffect.ActivityCancelled(
        new ActivationId(view.activation()), view.step(), view.stepName(),
        view.activityTitle(), Optional.ofNullable(view.messageName()),
        boundary, EndTranslation.terminationOf(view.termination()));
  }
}
