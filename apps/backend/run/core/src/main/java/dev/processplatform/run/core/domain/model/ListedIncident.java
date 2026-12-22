package dev.processplatform.run.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * Um incidente na lista do workspace, com a execução, o cartão, o quadro, o
 * processo e a versão de origem, para a tela levar a cada um.
 */
public record ListedIncident(RunId run, CardId card, BoardId board,
    ProcessRef process, Optional<String> processName, Incident incident) {

  public ListedIncident {
    Objects.requireNonNull(run, "run");
    Objects.requireNonNull(card, "card");
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(process, "process");
    processName = Texts.optional(processName);
    Objects.requireNonNull(incident, "incident");
  }
}
