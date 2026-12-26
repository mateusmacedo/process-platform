package dev.processplatform.board.config;

import java.time.Clock;

import dev.processplatform.board.core.application.service.ActivateBinding;
import dev.processplatform.board.core.application.service.ListBindings;
import dev.processplatform.board.core.application.service.RemoveBinding;
import dev.processplatform.board.core.application.service.StartCardRun;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.core.domain.port.out.ProcessVersions;
import dev.processplatform.board.core.domain.port.out.StartOccurrences;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

/**
 * Os casos de uso do vínculo entre coluna e processo e do início manual da
 * execução no cartão.
 */
@ApplicationScoped
public class BindingUseCases {

  @Produces
  @ApplicationScoped
  ListBindings listBindings(Grants grants, Boards boards, Bindings bindings,
      StartOccurrences occurrences) {
    return new ListBindings(grants, boards, bindings, occurrences);
  }

  @Produces
  @ApplicationScoped
  ActivateBinding activateBinding(Grants grants, Boards boards,
      Columns columns, CardTypes cardTypes, Bindings bindings,
      ProcessVersions processes, Clock clock) {
    return new ActivateBinding(grants, new ActivateBinding.Reads(boards,
        columns, cardTypes, bindings, processes), clock);
  }

  @Produces
  @ApplicationScoped
  RemoveBinding removeBinding(Grants grants, Boards boards, Bindings bindings,
      Clock clock) {
    return new RemoveBinding(grants, boards, bindings, clock);
  }

  @Produces
  @ApplicationScoped
  StartCardRun startCardRun(Grants grants, Boards boards, Cards cards,
      Bindings bindings, Clock clock) {
    return new StartCardRun(grants, boards, cards, bindings,
        () -> new RunId(Ids.newId()), clock);
  }
}
