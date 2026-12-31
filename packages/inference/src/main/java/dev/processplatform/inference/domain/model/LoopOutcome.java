package dev.processplatform.inference.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * O que o laço devolve: o relatório, que não tem texto e pode ir para o log, e
 * as trocas das voltas concluídas, com as chamadas recusadas, para quem precisa
 * continuar a conversa. No fim por recusas repetidas, elas incluem a volta em
 * que as recusas aconteceram.
 */
public record LoopOutcome(LoopReport report, List<ToolExchange> history) {

  public LoopOutcome {
    Objects.requireNonNull(report, "report");
    history = List.copyOf(history);
  }
}
