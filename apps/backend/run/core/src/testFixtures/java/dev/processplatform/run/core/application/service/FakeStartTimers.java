package dev.processplatform.run.core.application.service;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.StartSubscription;
import dev.processplatform.run.core.domain.model.TimerEnd;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.StartTimers;
import io.smallrye.mutiny.Uni;

/** Anota o que foi pedido ao motor sobre os Inícios por tempo, na ordem. */
public class FakeStartTimers implements StartTimers {

  private final List<String> calls = new ArrayList<>();

  @Override
  public Uni<Void> arm(StartBinding binding, StartSubscription timer,
      int occurrences, String correlationId) {
    return Uni.createFrom()
        .item(() -> calls.add("arm " + named(binding.binding()) + " "
            + timer.node() + " depois de " + occurrences))
        .replaceWithVoid();
  }

  @Override
  public Uni<Void> close(WorkspaceId workspace, BoardId board,
      BindingRef binding, String node, TimerEnd reason) {
    return Uni.createFrom().item(() -> calls
        .add("close " + named(binding) + " " + node + " " + reason.value()))
        .replaceWithVoid();
  }

  private static String named(BindingRef binding) {
    return binding.key() + "@" + binding.version();
  }

  /** Os pedidos desde a última leitura. */
  public List<String> taken() {
    List<String> taken = List.copyOf(calls);
    calls.clear();
    return taken;
  }
}
