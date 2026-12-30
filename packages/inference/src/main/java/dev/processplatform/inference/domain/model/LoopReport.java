package dev.processplatform.inference.domain.model;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * O relatório de um laço, para o log e as medidas do serviço. Só tem códigos,
 * nomes registrados e contagens: nenhum texto do processo, da pessoa ou do
 * modelo.
 *
 * <p>
 * NOTE: quem lê decide por {@code end}; {@code lastStatus} só tem sentido com o
 * fim {@code PROVIDER}, porque sem volta concluída ele não diz nada.
 */
public record LoopReport(LoopEnd end, TurnStatus lastStatus, String gateReason,
    int turns, int reads, int parts, InferenceUsage usage,
    List<CallRecord> calls, Duration retryAfter) {

  public LoopReport {
    Objects.requireNonNull(end, "end");
    Objects.requireNonNull(lastStatus, "lastStatus");
    Objects.requireNonNull(gateReason, "gateReason");
    Objects.requireNonNull(usage, "usage");
    Objects.requireNonNull(retryAfter, "retryAfter");
    calls = List.copyOf(calls);
  }
}
