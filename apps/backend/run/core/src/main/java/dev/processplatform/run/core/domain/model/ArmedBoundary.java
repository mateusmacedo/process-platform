package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Uma borda que escuta por uma atividade ativa da execução: a etapa, a ativação
 * que ela atende, que falta no bloco desenhado por dentro, quem ela é, se
 * interrompe e, na borda por tempo, o instante em que vence e, na que se
 * repete, o ciclo dela.
 *
 * <p>
 * NOTE: a borda por tempo só está armada enquanto o relógio dela corre; a que
 * já disparou não aparece, a não ser à espera da ocorrência seguinte.
 */
public record ArmedBoundary(String step, Optional<ActivationId> activation,
    BoundaryRef boundary, boolean interrupting, Optional<Instant> dueAt,
    Optional<BoundaryCycle> cycle) {

  public ArmedBoundary {
    Texts.require(step, "a etapa");
    Objects.requireNonNull(activation, "activation");
    Objects.requireNonNull(boundary, "boundary");
    Objects.requireNonNull(dueAt, "dueAt");
    Objects.requireNonNull(cycle, "cycle");
  }

  /** A borda que não se repete. */
  public ArmedBoundary(String step, Optional<ActivationId> activation,
      BoundaryRef boundary, boolean interrupting, Optional<Instant> dueAt) {
    this(step, activation, boundary, interrupting, dueAt, Optional.empty());
  }

  /**
   * Quantas vezes a borda que se repete dispara, contadas do começo; vazio na
   * que não se repete e na que se repete sem fim. A que interrompe só dispara
   * na primeira ocorrência.
   */
  public Optional<Integer> occurrences() {
    return interrupting
        ? cycle.map(repeated -> 1)
        : cycle.flatMap(BoundaryCycle::occurrences);
  }

  /** As bordas armadas da ativação, na ordem do desenho. */
  public static List<ArmedBoundary> of(ActivationId activation,
      List<ArmedBoundary> armed) {
    return armed.stream()
        .filter(one -> one.activation().filter(activation::equals).isPresent())
        .toList();
  }
}
