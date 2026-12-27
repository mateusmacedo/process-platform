package dev.processplatform.run.core.domain.model;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import dev.processplatform.process.graph.domain.model.StartPoint;

/**
 * Uma ocorrência de um Início por evento, que pede ao quadro um cartão e a
 * execução dele. {@code cause} é o que a distingue das outras do mesmo Início:
 * o instante marcado, no tempo, ou o identificador do sinal ou da mensagem.
 *
 * <p>
 * WHY: o id da ocorrência e o da execução saem dela, e não de um sorteio: a
 * mesma ocorrência entregue de novo pede o mesmo cartão e a mesma execução.
 */
public record StartOccurrence(StartBinding binding, StartSubscription start,
    String cause, Instant at, Map<String, Object> values, CausalChain chain) {

  private static final String SEPARATOR = "/";

  public StartOccurrence {
    Objects.requireNonNull(binding, "binding");
    Objects.requireNonNull(start, "start");
    Texts.require(cause, "a causa da ocorrência");
    Objects.requireNonNull(at, "at");
    values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    Objects.requireNonNull(chain, "chain");
  }

  /** O id da ocorrência, único no workspace. */
  public String id() {
    return idOf(binding.board(), binding.binding().key(), start.node(), cause);
  }

  /** O id que a ocorrência do Início terá, antes de ela existir. */
  public static String idOf(BoardId board, String bindingKey, String node,
      String cause) {
    return String.join(SEPARATOR, board.value(), bindingKey, node, cause);
  }

  /** A mesma ocorrência, no instante em que ela foi gravada. */
  StartOccurrence recordedAt(Instant recorded) {
    return new StartOccurrence(binding, start, cause, recorded, values, chain);
  }

  /** A execução que a ocorrência abre. */
  public RunId run() {
    String name = String.join(SEPARATOR, "run",
        binding.workspace().value(), id());
    return new RunId(UUID
        .nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)).toString());
  }

  /** Por onde a execução começa. */
  public StartPoint.Triggered point() {
    return new StartPoint.Triggered(start.node(), start.definition(), values);
  }

  /** O título do cartão, com os nomes do processo e do Início. */
  public String title() {
    return binding.titleOf(start);
  }
}
