package dev.processplatform.run.core.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A corrida de um gateway baseado em eventos, já decidida: o gateway, a espera
 * que terminou primeiro, com o tipo do evento dela ({@code timer},
 * {@code signal} ou {@code message}), e as que fecharam sem acontecer.
 */
public record EventRace(Branch gateway, Branch winner,
    Optional<String> winnerTrigger, List<Branch> lost) {

  public EventRace {
    Objects.requireNonNull(gateway, "gateway");
    Objects.requireNonNull(winner, "winner");
    Objects.requireNonNull(winnerTrigger, "winnerTrigger");
    lost = List.copyOf(lost);
  }

  /** Uma etapa da corrida: o endereço no desenho e o nome na tela. */
  public record Branch(String step, String stepName) {

    public Branch {
      Texts.require(step, "a etapa da corrida");
      Texts.require(stepName, "o nome da etapa da corrida");
    }
  }
}
