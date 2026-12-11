package dev.playground.task.config;

import dev.playground.task.core.application.service.DecideTask;
import dev.playground.task.core.application.service.ListTasks;
import dev.playground.task.core.application.service.ViewTask;
import dev.playground.task.core.domain.port.out.Grants;
import dev.playground.task.core.domain.port.out.Tasks;
import dev.playground.task.persistence.TableName;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.time.Clock;

/**
 * WHY: os casos de uso do núcleo não conhecem CDI; aqui eles são montados à
 * mão e entregues ao container. {@code Grants} chega como proxy do bean de
 * cada requisição, e por isso os casos de uso podem viver a aplicação
 * inteira.
 */
@ApplicationScoped
public class UseCases {

  /** NOTE: {@code Singleton}, porque um record não aceita proxy. */
  @Produces
  @Singleton
  TableName tableName(TaskConfig config) {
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
  ListTasks listTasks(Grants grants, Tasks tasks) {
    return new ListTasks(grants, tasks);
  }

  @Produces
  @ApplicationScoped
  ViewTask viewTask(Grants grants, Tasks tasks) {
    return new ViewTask(grants, tasks);
  }

  @Produces
  @ApplicationScoped
  DecideTask decideTask(Grants grants, Tasks tasks, Clock clock) {
    return new DecideTask(grants, tasks, clock);
  }
}
