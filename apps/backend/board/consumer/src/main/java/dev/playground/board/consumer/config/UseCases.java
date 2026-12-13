package dev.playground.board.consumer.config;

import dev.playground.board.core.application.service.AdmitCapacityWaits;
import dev.playground.board.core.application.service.ApplyMilestone;
import dev.playground.board.core.application.service.CloseCardRun;
import dev.playground.board.core.application.service.FinishDelegatedCard;
import dev.playground.board.core.application.service.FollowDoneChildren;
import dev.playground.board.core.application.service.ReconcileCapacityWaits;
import dev.playground.board.core.application.service.ReleaseDelegatedSteps;
import dev.playground.board.core.domain.port.out.Bindings;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.CapacityWaits;
import dev.playground.board.core.domain.port.out.Cards;
import dev.playground.board.core.domain.port.out.Columns;
import dev.playground.board.persistence.TableName;
import dev.playground.outbox.OutboxSettings;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.time.Clock;

/**
 * WHY: os casos de uso do núcleo não conhecem CDI; aqui eles são montados à
 * mão sobre os adaptadores da tabela (lib {@code board-persistence}) e
 * entregues ao container.
 */
@ApplicationScoped
public class UseCases {

  /** NOTE: {@code Singleton}, porque um record não aceita proxy. */
  @Produces
  @Singleton
  TableName tableName(ConsumerConfig config) {
    return new TableName(config.tableName());
  }

  /**
   * A tabela e o barramento do publicador e da varredura da outbox (lib
   * {@code outbox}).
   *
   * <p>
   * NOTE: {@code Singleton}, porque um record não aceita proxy.
   */
  @Produces
  @Singleton
  OutboxSettings outboxSettings(ConsumerConfig config) {
    return new OutboxSettings(config.tableName(), config.domainBusArn());
  }

  /** NOTE: {@code Singleton}, porque um {@code Clock} do JDK não aceita proxy. */
  @Produces
  @Singleton
  Clock clock() {
    return Clock.systemUTC();
  }

  @Produces
  @ApplicationScoped
  FollowDoneChildren followDoneChildren(Boards boards, Columns columns,
      Cards cards, Clock clock) {
    return new FollowDoneChildren(boards, columns, cards, clock);
  }

  @Produces
  @ApplicationScoped
  ApplyMilestone applyMilestone(Boards boards, Columns columns, Cards cards,
      Bindings bindings, CapacityWaits waits, ConsumerConfig config,
      Clock clock) {
    return new ApplyMilestone(boards, columns, cards, bindings, waits,
        config.capacityWaitTimeout(), clock);
  }

  @Produces
  @ApplicationScoped
  AdmitCapacityWaits admitCapacityWaits(Boards boards, Columns columns,
      Cards cards, CapacityWaits waits, Clock clock) {
    return new AdmitCapacityWaits(boards, columns, cards, waits, clock);
  }

  @Produces
  @ApplicationScoped
  ReconcileCapacityWaits reconcileCapacityWaits(Boards boards,
      Columns columns, Cards cards, CapacityWaits waits, Clock clock) {
    return new ReconcileCapacityWaits(boards, columns, cards, waits, clock);
  }

  @Produces
  @ApplicationScoped
  CloseCardRun closeCardRun(Boards boards, Columns columns, Cards cards,
      CapacityWaits waits, Clock clock) {
    return new CloseCardRun(boards, columns, cards, waits, clock);
  }

  @Produces
  @ApplicationScoped
  ReleaseDelegatedSteps releaseDelegatedSteps(Cards cards, Clock clock) {
    return new ReleaseDelegatedSteps(cards, clock);
  }

  @Produces
  @ApplicationScoped
  FinishDelegatedCard finishDelegatedCard(Boards boards, Columns columns,
      Cards cards, Clock clock) {
    return new FinishDelegatedCard(boards, columns, cards, clock);
  }
}
