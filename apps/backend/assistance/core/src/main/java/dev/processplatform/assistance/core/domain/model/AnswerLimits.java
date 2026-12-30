package dev.processplatform.assistance.core.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;

import dev.processplatform.inference.domain.model.LoopLimits;
import dev.processplatform.inference.domain.model.PastTurn;
import dev.processplatform.inference.domain.model.ToolExchange;
import dev.processplatform.inference.domain.model.ToolResult;
import dev.processplatform.inference.domain.model.TurnRequest;

/**
 * O que limita a resposta: quantas tentativas uma sugestão tem, o prazo de cada
 * chamada, a espera entre duas, o teto de tokens da saída, os limites do laço,
 * os caracteres de uma leitura e do contexto inteiro, e de quanto em quanto
 * tempo se lê o pedido de parar ou cancelar.
 *
 * <p>
 * NOTE: o prazo total não está aqui: é o {@code deadline} da sugestão.
 */
public record AnswerLimits(int attempts, Duration callTimeout,
    Duration retryPause, int outputTokens, LoopLimits loop, int readingLength,
    int contextLength, Duration controlInterval) {

  private static final Duration LEASE_MARGIN = Duration.ofSeconds(10);

  public AnswerLimits {
    Objects.requireNonNull(callTimeout, "callTimeout");
    Objects.requireNonNull(retryPause, "retryPause");
    Objects.requireNonNull(loop, "loop");
    Objects.requireNonNull(controlInterval, "controlInterval");
  }

  /**
   * NOTE: a posse dura a chamada e o que vem depois dela. Tem de caber no tempo
   * em que a fila esconde a mensagem, para a entrega seguinte já a achar livre.
   */
  public Instant leaseEnd(Instant now) {
    return now.plus(callTimeout).plus(LEASE_MARGIN);
  }

  /** Se a entrada com o que as ferramentas devolveram ainda cabe. */
  public boolean fitsContext(TurnRequest request) {
    long length = ModelInput.lengthOf(request.input());
    for (PastTurn turn : request.history()) {
      for (ToolExchange exchange : turn.exchanges()) {
        length += ModelInput.lengthOf(exchange.call().arguments())
            + ModelInput.lengthOf(exchange.result().value());
      }
    }
    return length <= contextLength;
  }

  /** A leitura que não cabe é recusada, e nunca cortada no meio. */
  public ToolResult reading(Map<String, Object> value) {
    return ModelInput.lengthOf(value) > readingLength
        ? ToolResult.refused("reading_too_long")
        : ToolResult.of(value);
  }
}
