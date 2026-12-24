package dev.processplatform.run.core.domain.model;

import java.util.Set;

/**
 * Os comandos internos do serviço, da API para o worker, que passam pelo
 * barramento sem esquema no {@code contracts} (ADR 0040): as intervenções, o
 * sinal e a resolução de incidente (ADR 0043), e o pedido de migração e a
 * análise dela. Os outros fatos sem esquema ficam só na outbox.
 */
public final class InternalCommands {

  /** NOTE: a lista fechada também dá o nome do span da mensagem (ADR 0055). */
  public static final Set<String> TYPES = Set.of("run.cancel-requested.v1",
      "run.pause-requested.v1", "run.resume-requested.v1",
      "run.signal-requested.v1", "run.incident-resolution-requested.v1",
      "run.migrate-requested.v1", "run.analysis-requested.v1");

  private InternalCommands() {
  }
}
