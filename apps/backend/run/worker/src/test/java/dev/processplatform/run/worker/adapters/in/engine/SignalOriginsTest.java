package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.plan;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.CLOSED;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.STOP;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.awaiting;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.catching;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.waiting;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.wrapping;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.run.core.domain.model.SignalSubscription;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ExceptionView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.SignalListenerView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.SignalListeners;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.SignalSubscriptions;

/** De onde vem cada escuta: a espera da etapa ou uma borda dela. */
class SignalOriginsTest {

  private static final ExceptionView INTERRUPTING = new ExceptionView("b", "b",
      true);

  private static List<EffectView> described(Graph drawn,
      SignalSubscription... subscriptions) {
    return SignalOrigins.describedIn(plan(drawn),
        List.of(new SignalSubscriptions(List.of(subscriptions))));
  }

  private static List<EffectView> listeners(SignalListenerView... views) {
    return List.of(new SignalListeners(List.of(views)));
  }

  @Test
  void theWaitListensByItself() {
    assertEquals(
        listeners(new SignalListenerView("w", "w", "token-1", STOP, null)),
        described(awaiting(waiting("w", "parada")),
            new SignalSubscription("w", "token-1", STOP)));
  }

  @Test
  void eachSignalOfTheStepNamesTheBoundaryThatCatchesIt() {
    Graph drawn = guarded(task("pagar"), catching("b", "pagar", "parada"),
        catching("c", "pagar", "fechado").with(NodeField.INTERRUPTING, false));

    assertEquals(
        listeners(
            new SignalListenerView("pagar", "pagar", "token-1", STOP,
                INTERRUPTING),
            new SignalListenerView("pagar", "pagar", "token-1", CLOSED,
                new ExceptionView("c", "c", false))),
        described(drawn, new SignalSubscription("pagar", "token-1", STOP),
            new SignalSubscription("pagar", "token-1", CLOSED)));
  }

  @Test
  void theCatchOfAnySignalKeepsNoName() {
    assertEquals(
        listeners(new SignalListenerView("pagar", "pagar", "token-1", null,
            INTERRUPTING)),
        described(guarded(task("pagar"), catching("b", "pagar", null)),
            new SignalSubscription("pagar", "token-1", null)));
  }

  @Test
  void theSubscriptionSharedByTheWaitAndTheBoundaryNamesBoth() {
    assertEquals(
        listeners(new SignalListenerView("w", "w", "token-1", STOP, null),
            new SignalListenerView("w", "w", "token-1", STOP, INTERRUPTING)),
        described(
            guarded(waiting("w", "parada"), catching("b", "w", "parada")),
            new SignalSubscription("w", "token-1", STOP)));
  }

  @Test
  void theWaitComesBeforeTheBoundariesWhateverTheOrderOfTheSubscriptions() {
    Graph drawn = guarded(waiting("w", "parada"),
        catching("b", "w", "fechado"), catching("c", "w", null));

    assertEquals(
        listeners(new SignalListenerView("w", "w", "token-1", STOP, null),
            new SignalListenerView("w", "w", "token-1", CLOSED, INTERRUPTING),
            new SignalListenerView("w", "w", "token-1", null,
                new ExceptionView("c", "c", true))),
        described(drawn, new SignalSubscription("w", "token-1", CLOSED),
            new SignalSubscription("w", "token-1", null),
            new SignalSubscription("w", "token-1", STOP)));
  }

  @Test
  void theBoundaryOfTheEmbeddedSubprocessAndTheWaitInsideItAreTold() {
    assertEquals(
        listeners(
            new SignalListenerView("sp", "sp", "token-1", STOP, INTERRUPTING),
            new SignalListenerView("sp/w", "w", "token-2", STOP, null)),
        described(
            guarded(wrapping("sp", waiting("w", "parada")),
                catching("b", "sp", "parada")),
            new SignalSubscription("sp", "token-1", STOP),
            new SignalSubscription("sp/w", "token-2", STOP)));
  }

  @Test
  void theOtherEffectsStayAsTheyWere() {
    List<EffectView> effects = List
        .of(new EffectView.Finished("completed", "Fim"));

    assertEquals(effects,
        SignalOrigins.describedIn(plan(awaiting(waiting("w", "parada"))),
            effects));
  }
}
