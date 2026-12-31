package dev.processplatform.inference.langchain4j;

import io.smallrye.mutiny.Uni;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** A chave de mentira: conta as invalidações e troca o valor quando pedem. */
final class CountingKey implements ProviderKey {

  static final String MARKER = "marcador-da-chave-4711";

  private final AtomicInteger invalidations = new AtomicInteger();
  private volatile Supplier<Uni<String>> source;

  CountingKey() {
    this(() -> Uni.createFrom().item(MARKER));
  }

  CountingKey(Supplier<Uni<String>> source) {
    this.source = source;
  }

  void rotateTo(String value) {
    source = () -> Uni.createFrom().item(value);
  }

  int invalidations() {
    return invalidations.get();
  }

  @Override
  public Uni<String> value() {
    return Uni.createFrom().deferred(() -> source.get());
  }

  @Override
  public void invalidate() {
    invalidations.incrementAndGet();
  }
}
