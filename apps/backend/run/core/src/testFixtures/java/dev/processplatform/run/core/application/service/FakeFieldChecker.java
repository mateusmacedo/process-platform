package dev.processplatform.run.core.application.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.FieldVerdict;
import dev.processplatform.run.core.domain.port.out.FieldChecker;
import io.smallrye.mutiny.Uni;

/**
 * Conferidor de campo de teste: aceita tudo, menos o endereço para o qual o
 * teste escolheu outro veredito, e guarda os lotes que recebeu.
 */
public final class FakeFieldChecker implements FieldChecker {

  private final Map<String, FieldVerdict> verdicts = new HashMap<>();
  private final List<Batch> batches = new ArrayList<>();
  private boolean silent;

  public void answer(String address, FieldVerdict verdict) {
    verdicts.put(address, verdict);
  }

  public void staySilent() {
    silent = true;
  }

  public List<Batch> batches() {
    return List.copyOf(batches);
  }

  @Override
  public Uni<List<FieldVerdict>> checkAll(Batch batch) {
    batches.add(batch);
    if (silent) {
      return Uni.createFrom().nothing();
    }
    return Uni.createFrom().item(batch.values().stream()
        .map(value -> verdicts.getOrDefault(value.address(),
            FieldVerdict.ACCEPTED))
        .toList());
  }
}
