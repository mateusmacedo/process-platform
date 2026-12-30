package dev.processplatform.inference.domain.model;

import java.util.List;

/**
 * Uma volta já feita, que o pedido seguinte leva ao fornecedor. A continuação é
 * nula quando não há o que devolver.
 */
public record PastTurn(List<ToolExchange> exchanges,
    TurnContinuation continuation) {

  public PastTurn {
    exchanges = List.copyOf(exchanges);
  }

  public PastTurn(List<ToolExchange> exchanges) {
    this(exchanges, null);
  }

  // WHY: o toString do record chamaria o do adaptador, e o conteúdo opaco não
  // pode depender dele para ficar fora de um log.
  @Override
  public String toString() {
    return "PastTurn[exchanges=" + exchanges + ", continuation="
        + (continuation == null ? "absent" : "present") + "]";
  }
}
