package dev.processplatform.run.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * O estado novo de um agregado e os fatos da mudança.
 *
 * <p>
 * NOTE: sem fatos, nada mudou e nada é gravado; a exceção é a escuta de sinais
 * ({@link SignalListening}) e a espera de mensagens ({@link MessageListening})
 * da execução, que mudam sem ser um fato.
 */
public record Change<T>(T state, List<RunFact> facts) {

  public Change {
    Objects.requireNonNull(state, "state");
    facts = List.copyOf(facts);
  }

  public static <T> Change<T> none(T state) {
    return new Change<>(state, List.of());
  }

  public static <T> Change<T> of(T state, RunFact fact) {
    return new Change<>(state, List.of(fact));
  }

  public boolean isEmpty() {
    return facts.isEmpty();
  }

  /** Aplica a mudança seguinte sobre o estado novo, somando os fatos. */
  public Change<T> andThen(Function<T, Change<T>> next) {
    Change<T> following = next.apply(state);
    List<RunFact> all = new ArrayList<>(facts);
    all.addAll(following.facts());
    return new Change<>(following.state(), all);
  }
}
