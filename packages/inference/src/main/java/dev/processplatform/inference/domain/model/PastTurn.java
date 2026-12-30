package dev.processplatform.inference.domain.model;

import java.util.List;

/** Uma volta já feita, que o pedido seguinte leva ao fornecedor. */
public record PastTurn(List<ToolExchange> exchanges) {

  public PastTurn {
    exchanges = List.copyOf(exchanges);
  }
}
