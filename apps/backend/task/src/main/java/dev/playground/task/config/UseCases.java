package dev.playground.task.config;

import dev.playground.task.core.application.service.AssignTask;
import dev.playground.task.core.application.service.ClaimTask;
import dev.playground.task.core.application.service.DecideTask;
import dev.playground.task.core.application.service.ListChanges;
import dev.playground.task.core.application.service.ListMyTasks;
import dev.playground.task.core.application.service.ListTaskActivity;
import dev.playground.task.core.application.service.ListTasks;
import dev.playground.task.core.application.service.ReleaseTask;
import dev.playground.task.core.application.service.ViewTask;
import dev.playground.task.core.domain.port.out.Changes;
import dev.playground.task.core.domain.port.out.Grants;
import dev.playground.task.core.domain.port.out.People;
import dev.playground.task.core.domain.port.out.TaskActivities;
import dev.playground.task.core.domain.port.out.Tasks;
import dev.playground.task.persistence.TableName;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.time.Clock;

/**
 * WHY: os casos de uso do núcleo não conhecem CDI; aqui eles são montados à
 * mão e entregues ao container. {@code Grants} e {@code People} chegam como
 * proxy do bean de cada requisição, e por isso os casos de uso podem viver a
 * aplicação inteira.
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
  ListTasks listTasks(Grants grants, People people, Tasks tasks) {
    return new ListTasks(grants, people, tasks);
  }

  @Produces
  @ApplicationScoped
  ListMyTasks listMyTasks(Grants grants, People people, Tasks tasks) {
    return new ListMyTasks(grants, people, tasks);
  }

  @Produces
  @ApplicationScoped
  ViewTask viewTask(Grants grants, People people, Tasks tasks) {
    return new ViewTask(grants, people, tasks);
  }

  @Produces
  @ApplicationScoped
  ListTaskActivity listTaskActivity(Grants grants, People people,
      Tasks tasks, TaskActivities activities) {
    return new ListTaskActivity(grants, people, tasks, activities);
  }

  @Produces
  @ApplicationScoped
  ListChanges listChanges(Grants grants, Changes changes, Clock clock) {
    return new ListChanges(grants, changes, clock);
  }

  @Produces
  @ApplicationScoped
  DecideTask decideTask(Grants grants, People people, Tasks tasks,
      Clock clock) {
    return new DecideTask(grants, people, tasks, clock);
  }

  @Produces
  @ApplicationScoped
  ClaimTask claimTask(Grants grants, People people, Tasks tasks,
      Clock clock) {
    return new ClaimTask(grants, people, tasks, clock);
  }

  @Produces
  @ApplicationScoped
  ReleaseTask releaseTask(Grants grants, Tasks tasks, Clock clock) {
    return new ReleaseTask(grants, tasks, clock);
  }

  @Produces
  @ApplicationScoped
  AssignTask assignTask(Grants grants, People people, Tasks tasks,
      Clock clock) {
    return new AssignTask(grants, people, tasks, clock);
  }
}
