package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * A última ocorrência de um Início, para a tela do vínculo.
 *
 * <p>
 * NOTE: {@code count} é a contagem do Início por tempo depois desta ocorrência,
 * de onde sai o próximo disparo; falta no sinal e na mensagem.
 */
public record LastStart(BoardId board, String bindingKey, String node,
    Instant at, Optional<RunId> run, Optional<StartRefusal> refusal,
    Optional<Count> count) {

  /** Quantas ocorrências já houve desde o instante. */
  public record Count(Instant since, int occurrences) {

    public Count {
      Objects.requireNonNull(since, "since");
      Texts.requirePositive(occurrences, "a contagem de ocorrências");
    }
  }

  public LastStart {
    Objects.requireNonNull(board, "board");
    Texts.require(bindingKey, "a chave do vínculo");
    Texts.require(node, "o nó do Início");
    Objects.requireNonNull(at, "at");
    Objects.requireNonNull(run, "run");
    Objects.requireNonNull(refusal, "refusal");
    Objects.requireNonNull(count, "count");
  }
}
