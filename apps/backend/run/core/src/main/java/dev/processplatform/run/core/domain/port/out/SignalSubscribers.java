package dev.processplatform.run.core.domain.port.out;

import java.util.List;

import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** Quem escuta um sinal no workspace. */
public interface SignalSubscribers {

  /**
   * As execuções do workspace com inscrição no sinal desse nome ou em qualquer
   * sinal, cada uma uma vez.
   */
  Uni<List<RunId>> hearing(WorkspaceId workspace, String signalName);
}
