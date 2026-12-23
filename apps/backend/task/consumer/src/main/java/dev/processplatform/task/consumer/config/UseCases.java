package dev.processplatform.task.consumer.config;

import java.time.Clock;

import dev.processplatform.outbox.OutboxSettings;
import dev.processplatform.task.consumer.adapters.in.queue.RunEndings;
import dev.processplatform.task.core.application.service.ApplyDecisionRejection;
import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.task.core.application.service.BlockRunTasks;
import dev.processplatform.task.core.application.service.CloseRunTasks;
import dev.processplatform.task.core.application.service.CompleteDelegatedTask;
import dev.processplatform.task.core.application.service.OpenTask;
import dev.processplatform.task.core.application.service.ReleaseRunTasks;
import dev.processplatform.task.core.application.service.SupersedeMigratedTasks;
import dev.processplatform.task.core.application.service.WithdrawTask;
import dev.processplatform.task.core.domain.port.out.Tasks;
import dev.processplatform.task.persistence.TableName;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

/**
 * A raiz de composição do consumidor: o que a lib {@code outbox} pede para
 * montar o publicador e a varredura na tabela do {@code task}, e os casos de
 * uso que a fila de entrada aciona, sobre as tarefas da lib
 * {@code task-persistence}.
 */
@ApplicationScoped
public class UseCases {

  /** NOTE: {@code Singleton}, porque um record não aceita proxy. */
  @Produces
  @Singleton
  OutboxSettings outboxSettings(ConsumerConfig config) {
    return new OutboxSettings(config.tableName(), config.domainBusArn());
  }

  /** NOTE: {@code Singleton}, porque um record não aceita proxy. */
  @Produces
  @Singleton
  TableName tableName(ConsumerConfig config) {
    return new TableName(config.tableName());
  }

  /** NOTE: {@code Singleton}, porque um {@code Clock} do JDK não aceita proxy. */
  @Produces
  @Singleton
  Clock clock() {
    return Clock.systemUTC();
  }

  @Produces
  @ApplicationScoped
  OpenTask openTask(Tasks tasks, Clock clock) {
    return new OpenTask(tasks, clock);
  }

  @Produces
  @ApplicationScoped
  BlockRunTasks blockRunTasks(Tasks tasks, Clock clock) {
    return new BlockRunTasks(tasks, clock);
  }

  @Produces
  @ApplicationScoped
  ReleaseRunTasks releaseRunTasks(Tasks tasks, Clock clock) {
    return new ReleaseRunTasks(tasks, clock);
  }

  @Produces
  @ApplicationScoped
  ApplyDecisionRejection applyDecisionRejection(Tasks tasks, Clock clock) {
    return new ApplyDecisionRejection(tasks, clock);
  }

  @Produces
  @ApplicationScoped
  CloseRunTasks closeRunTasks(Tasks tasks, Clock clock) {
    return new CloseRunTasks(tasks, clock);
  }

  @Produces
  @ApplicationScoped
  SupersedeMigratedTasks supersedeMigratedTasks(Tasks tasks, Clock clock) {
    return new SupersedeMigratedTasks(tasks, clock);
  }

  /** NOTE: {@code Singleton}, porque um record não aceita proxy. */
  @Produces
  @Singleton
  RunEndings runEndings(CloseRunTasks closeRunTasks,
      SupersedeMigratedTasks supersedeMigratedTasks) {
    return new RunEndings(closeRunTasks, supersedeMigratedTasks);
  }

  /** NOTE: avalia a regra que mostra cada campo do formulário (ADR 0019). */
  @Produces
  @ApplicationScoped
  ExpressionEngine expressionEngine() {
    return new CelExpressionEngine();
  }

  @Produces
  @ApplicationScoped
  CompleteDelegatedTask completeDelegatedTask(Tasks tasks, Clock clock,
      ExpressionEngine expressions) {
    return new CompleteDelegatedTask(tasks, clock, expressions);
  }

  @Produces
  @ApplicationScoped
  WithdrawTask withdrawTask(Tasks tasks, Clock clock) {
    return new WithdrawTask(tasks, clock);
  }
}
