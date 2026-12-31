package dev.processplatform.assistance.core.application.service;

import java.util.List;

import dev.processplatform.assistance.core.domain.model.SuggestionFailure;
import dev.processplatform.assistance.core.domain.model.UnknownData;
import dev.processplatform.inference.domain.model.ToolExchange;

/** O dado inexistente que o modelo citou e não corrigiu até aqui. */
final class UncorrectedData {

  private UncorrectedData() {
  }

  /**
   * A parte recusada por citar um dado que não existe deixa o nome dele, e a
   * parte aceita depois dela o apaga.
   */
  static UnknownData after(UnknownData before, List<ToolExchange> exchanges) {
    UnknownData cited = before;
    for (ToolExchange exchange : exchanges) {
      if (DeliverPart.isStored(exchange.result())) {
        cited = null;
      } else if (SuggestionFailure.UNKNOWN_DATA.value()
          .equals(exchange.result().refusalCode())) {
        cited = UnknownData.citedIn(exchange.call().arguments())
            .orElse(null);
      }
    }
    return cited;
  }
}
