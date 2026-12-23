package dev.processplatform.run.worker.adapters.out.rest;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.context.Context;
import io.quarkus.opentelemetry.runtime.QuarkusContextStorage;
import io.quarkus.vertx.core.runtime.context.VertxContextSafetyToggle;
import io.smallrye.common.vertx.VertxContext;
import io.smallrye.mutiny.Uni;
import io.vertx.core.Vertx;
import java.util.function.Supplier;

/** Mantém o trace de quem chama num cliente REST que busca token. */
final class CallerTrace {

  private CallerTrace() {
  }

  // WHY: o filtro OIDC suspende a cadeia para buscar o token e a retoma fora da
  // thread de quem chamou, e o span do cliente sairia sem pai; num contexto
  // duplicado do Vert.x o trace acompanha a retomada.
  static <T> Uni<T> keeping(Vertx vertx, Supplier<Uni<T>> call) {
    return Uni.createFrom().deferred(() -> {
      Context caller = Context.current();
      if (!Span.fromContext(caller).getSpanContext().isValid()) {
        return call.get();
      }
      io.vertx.core.Context traced = VertxContext
          .createNewDuplicatedContext(vertx.getOrCreateContext());
      VertxContextSafetyToggle.setContextSafe(traced, true);
      QuarkusContextStorage.INSTANCE.attach(traced, caller);
      return Uni.createFrom().<T>deferred(call::get).runSubscriptionOn(
          task -> traced.runOnContext(ignored -> task.run()));
    });
  }
}
