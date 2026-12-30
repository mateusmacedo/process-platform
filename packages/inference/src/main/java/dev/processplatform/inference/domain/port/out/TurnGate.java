package dev.processplatform.inference.domain.port.out;

import dev.processplatform.inference.domain.model.Admission;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.ToolCall;
import dev.processplatform.inference.domain.model.TurnRequest;
import io.smallrye.mutiny.Uni;

/**
 * O que o serviço controla em volta de cada volta: permissão, dinheiro, posse
 * e parada. A volta é numerada pela posição na sugestão: a primeira de um laço
 * é o tamanho do histórico mais 1.
 */
public interface TurnGate {

  /** Autoriza e reserva o teto antes de qualquer envio ao fornecedor. */
  Uni<Admission> admitTurn(TurnRequest request, int turn, long maxCostMicros);

  /** Autoriza antes de a ferramenta rodar. */
  Uni<Admission> admitCall(ToolCall call);

  /**
   * Liquida a volta. Só é chamado quando o fim dela chega: volta cancelada ou
   * interrompida por queda fica com a reserva.
   */
  Uni<Void> turnEnded(int turn, InferenceEvent.TurnEnded ended);

  /**
   * Termina, com a negação, quando a volta em andamento tem de parar. Enquanto
   * pode seguir, não termina.
   */
  Uni<Admission> interrupted();
}
