package dev.processplatform.run.core.application.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import dev.processplatform.run.core.domain.model.AppliedDelivery;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.AppliedDeliveries;
import io.smallrye.mutiny.Uni;

/** O arquivo das entregas aplicadas em memória. */
public final class InMemoryAppliedDeliveries implements AppliedDeliveries {

  private final Map<String, AppliedDelivery> kept = new ConcurrentHashMap<>();

  @Override
  public Uni<Void> keep(WorkspaceId workspace, RunId run,
      List<AppliedDelivery> deliveries) {
    deliveries.forEach(delivery -> kept.put(
        keyOf(workspace, run, delivery.kind(), delivery.id()), delivery));
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<Optional<AppliedDelivery>> find(WorkspaceId workspace, RunId run,
      AppliedDelivery.Kind kind, String id) {
    return Uni.createFrom().item(
        Optional.ofNullable(kept.get(keyOf(workspace, run, kind, id))));
  }

  private static String keyOf(WorkspaceId workspace, RunId run,
      AppliedDelivery.Kind kind, String id) {
    return workspace.value() + " " + run.value() + " " + kind + " " + id;
  }
}
