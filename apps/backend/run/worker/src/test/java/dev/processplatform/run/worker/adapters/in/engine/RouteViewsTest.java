package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.BranchView;

/** O Início usado e a corrida de um gateway de eventos na projeção. */
class RouteViewsTest {

  private static final RunEffect.EventRaceDecided RACE = new RunEffect.EventRaceDecided(
      "espera", "", "resposta", "Resposta", "token-2",
      List.of(new RunEffect.LostWait("prazo", "token-3", "")));

  private static RunEffect resolved(String step, RunEffect.ResolvedBy by) {
    return new RunEffect.StepResolved(step, "Resposta", by, List.of(),
        List.of(), null);
  }

  @Test
  void theStartNobodyChoseIsNotProjected() {
    assertEquals(List.of(),
        RouteViews.started(new RunEffect.ProcessStarted()));
  }

  @Test
  void theStartOfAnEventIsProjectedWithTheNameOfTheEvent() {
    assertEquals(
        List.of(new EffectView.StartTaken("pedido", "Pedido recebido",
            "message", "Pedido")),
        RouteViews.started(new RunEffect.ProcessStarted("pedido",
            "Pedido recebido", EventDefinition.Type.MESSAGE, "Pedido")));
  }

  @Test
  void theUnnamedPlainStartIsProjectedWithItsAddress() {
    assertEquals(
        List.of(new EffectView.StartTaken("manual", "manual", null, null)),
        RouteViews.started(
            new RunEffect.ProcessStarted("manual", "", null, null)));
  }

  @ParameterizedTest
  @CsvSource({"DEADLINE,timer", "SIGNAL,signal", "MESSAGE,message",
      "PERSON,", "ACTIVITY,", "ENGINE,"})
  void theRaceSaysWhichTypeOfEventCameFirst(RunEffect.ResolvedBy by,
      String trigger) {
    List<RunEffect> step = List.of(RACE, resolved("outra", by),
        resolved("resposta", by));

    assertEquals(
        List.of(new EffectView.EventRaceDecided("espera", "espera",
            new BranchView("resposta", "Resposta"), trigger,
            List.of(new BranchView("prazo", "prazo")))),
        RouteViews.decided(RACE, step));
  }

  @Test
  void theRaceWithoutTheResolutionOfTheWinnerHasNoType() {
    EffectView.EventRaceDecided decided = (EffectView.EventRaceDecided) RouteViews
        .decided(RACE, List.of(RACE)).getFirst();

    assertNull(decided.trigger());
  }
}
