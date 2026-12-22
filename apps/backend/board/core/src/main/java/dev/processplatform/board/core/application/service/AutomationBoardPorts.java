package dev.processplatform.board.core.application.service;

import java.util.Objects;

import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import dev.processplatform.board.core.domain.port.out.Columns;

/** As portas do quadro que uma automação lê ou altera. */
public record AutomationBoardPorts(Boards boards, Columns columns,
    CardTypes cardTypes, Bindings bindings) {

  public AutomationBoardPorts {
    Objects.requireNonNull(boards, "boards");
    Objects.requireNonNull(columns, "columns");
    Objects.requireNonNull(cardTypes, "cardTypes");
    Objects.requireNonNull(bindings, "bindings");
  }
}
