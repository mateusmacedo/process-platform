package dev.processplatform.run.core.domain.port.out;

import java.util.List;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.AppliedDelivery;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * O registro das entregas que a execução já aplicou e não guarda mais na
 * memória. Ele não vence: a execução pode receber a repetição enquanto durar.
 */
public interface AppliedDeliveries {

  /** Guarda as entregas; repetir a chamada não muda nada. */
  Uni<Void> keep(WorkspaceId workspace, RunId run,
      List<AppliedDelivery> deliveries);

  /** A entrega guardada, lida depois de toda gravação concluída. */
  Uni<Optional<AppliedDelivery>> find(WorkspaceId workspace, RunId run,
      AppliedDelivery.Kind kind, String id);
}
