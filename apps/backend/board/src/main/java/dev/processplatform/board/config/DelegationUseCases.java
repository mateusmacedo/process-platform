package dev.processplatform.board.config;

import java.time.Clock;

import dev.processplatform.board.core.application.service.DelegateTask;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.core.domain.port.out.Tasks;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

/** O caso de uso da delegação de uma etapa do processo a um cartão filho. */
@ApplicationScoped
public class DelegationUseCases {

  @Produces
  @ApplicationScoped
  DelegateTask delegateTask(Grants grants, Boards boards, Columns columns,
      Cards cards, Tasks tasks, Clock clock) {
    return new DelegateTask(grants, boards, columns, cards, tasks,
        () -> new CardId(Ids.newId()), clock);
  }
}
