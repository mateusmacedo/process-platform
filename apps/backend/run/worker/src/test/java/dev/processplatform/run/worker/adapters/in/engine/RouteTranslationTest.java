package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.run.core.domain.model.EventRace;
import dev.processplatform.run.core.domain.model.EventRace.Branch;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.StartTaken;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.BranchView;

/**
 * O Início usado, as entradas da chamada e a corrida de um gateway de eventos na
 * língua do {@code run-core}, e a forma em que eles viajam no histórico.
 */
class RouteTranslationTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final BranchView WINNER = new BranchView("resposta",
      "Resposta");
  private static final List<BranchView> LOST = List
      .of(new BranchView("prazo", "Prazo"));

  private static InterpreterEffect effectOf(EffectView view) {
    return EffectTranslation.effectsOf(List.of(view)).getFirst();
  }

  private static EffectView throughTheHistory(EffectView view)
      throws JsonProcessingException {
    return JSON.readValue(JSON.writeValueAsString(view), EffectView.class);
  }

  @Test
  void theStartOfAMessageGoesWithTheNameOfIt() throws JsonProcessingException {
    EffectView taken = new EffectView.StartTaken("pedido", "Pedido recebido",
        "message", "Pedido");

    assertEquals(
        new InterpreterEffect.RunStartTaken(new StartTaken("pedido",
            "Pedido recebido", Optional.of("message"),
            Optional.of("Pedido"))),
        effectOf(taken));
    assertEquals(taken, throughTheHistory(taken));
  }

  @Test
  void thePlainStartGoesWithoutATrigger() throws JsonProcessingException {
    EffectView taken = new EffectView.StartTaken("manual", "Aberto à mão",
        null, null);

    String written = JSON.writeValueAsString(taken);

    assertFalse(written.contains("trigger"));
    assertFalse(written.contains("eventName"));
    assertEquals(new InterpreterEffect.RunStartTaken(new StartTaken("manual",
        "Aberto à mão", Optional.empty(), Optional.empty())), effectOf(taken));
    assertEquals(taken, throughTheHistory(taken));
  }

  @Test
  void theInputsOfTheCallGoByName() throws JsonProcessingException {
    List<String> names = List.of("pedido", "valor");
    EffectView received = new EffectView.InputsReceived(names);

    assertEquals(new InterpreterEffect.InputsReceived(names),
        effectOf(received));
    assertEquals(received, throughTheHistory(received));
  }

  @Test
  void theRaceGoesWithWhoWonAndWhoLost() throws JsonProcessingException {
    EffectView decided = new EffectView.EventRaceDecided("espera",
        "Resposta ou prazo", WINNER, "message", LOST);

    assertEquals(
        new InterpreterEffect.EventRaceDecided(
            new EventRace(new Branch("espera", "Resposta ou prazo"),
                new Branch("resposta", "Resposta"), Optional.of("message"),
                List.of(new Branch("prazo", "Prazo")))),
        effectOf(decided));
    assertEquals(decided, throughTheHistory(decided));
  }

  @Test
  void theRaceWithoutAKnownTriggerLeavesItOut()
      throws JsonProcessingException {
    EffectView decided = new EffectView.EventRaceDecided("espera",
        "Resposta ou prazo", WINNER, null, LOST);

    assertFalse(JSON.writeValueAsString(decided).contains("trigger"));
    assertEquals(decided, throughTheHistory(decided));
  }
}
