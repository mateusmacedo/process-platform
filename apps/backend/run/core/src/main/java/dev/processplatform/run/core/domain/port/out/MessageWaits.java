package dev.processplatform.run.core.domain.port.out;

import java.util.List;

import dev.processplatform.process.graph.domain.model.MessageCorrelation.Candidate;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** Quem espera uma mensagem no workspace. */
public interface MessageWaits {

  /**
   * As ativações do workspace à espera da mensagem desse nome, cada uma com o
   * que exige das chaves de correlação dela.
   */
  Uni<List<Candidate<MessageTarget>>> awaiting(WorkspaceId workspace,
      String messageName);
}
