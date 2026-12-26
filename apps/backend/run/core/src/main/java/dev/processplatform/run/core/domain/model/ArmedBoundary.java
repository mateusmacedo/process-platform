package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Uma borda que escuta por uma atividade ativa da execução: a etapa, a ativação
 * que ela atende, que falta no bloco desenhado por dentro, quem ela é, se
 * interrompe e, na borda por tempo, o instante em que vence.
 *
 * <p>
 * NOTE: a borda por tempo só está armada enquanto o relógio dela corre; a que
 * já disparou não aparece.
 */
public record ArmedBoundary(String step, Optional<ActivationId> activation,
    BoundaryRef boundary, boolean interrupting, Optional<Instant> dueAt) {

  public ArmedBoundary {
    Texts.require(step, "a etapa");
    Objects.requireNonNull(activation, "activation");
    Objects.requireNonNull(boundary, "boundary");
    Objects.requireNonNull(dueAt, "dueAt");
  }

  /** As bordas armadas da ativação, na ordem do desenho. */
  public static List<ArmedBoundary> of(ActivationId activation,
      List<ArmedBoundary> armed) {
    return armed.stream()
        .filter(one -> one.activation().filter(activation::equals).isPresent())
        .toList();
  }
}
