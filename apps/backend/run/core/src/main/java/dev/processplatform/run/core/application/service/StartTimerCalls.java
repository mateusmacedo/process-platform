package dev.processplatform.run.core.application.service;

import java.util.List;
import java.util.function.Function;

import dev.processplatform.run.core.domain.model.StartSubscription;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/** As chamadas ao agendamento de vários Inícios, uma depois da outra. */
final class StartTimerCalls {

  private StartTimerCalls() {
  }

  static Uni<Void> each(List<StartSubscription> starts,
      Function<StartSubscription, Uni<Void>> call) {
    return Multi.createFrom().iterable(starts).onItem()
        .transformToUniAndConcatenate(call::apply).collect().asList()
        .replaceWithVoid();
  }
}
