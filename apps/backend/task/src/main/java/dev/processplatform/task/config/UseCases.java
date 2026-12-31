package dev.processplatform.task.config;

import dev.processplatform.task.persistence.LoggedHiddenChanges;
import dev.processplatform.task.core.domain.port.out.FieldCheckReceipts;
import java.util.Map;
import java.time.Clock;
import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.task.core.application.service.AssignTask;
import dev.processplatform.task.core.application.service.ChangeTaskPriority;
import dev.processplatform.task.core.application.service.CheckTaskField;
import dev.processplatform.task.core.application.service.ClaimTask;
import dev.processplatform.task.core.application.service.DecideTask;
import dev.processplatform.task.core.application.service.DecisionFiles;
import dev.processplatform.task.core.application.service.DownloadTaskFile;
import dev.processplatform.task.core.application.service.FieldChecks;
import dev.processplatform.task.core.application.service.FindEligibleTasks;
import dev.processplatform.task.core.application.service.ListChanges;
import dev.processplatform.task.core.application.service.ListMyTasks;
import dev.processplatform.task.core.application.service.ListTaskActivity;
import dev.processplatform.task.core.application.service.ListTasks;
import dev.processplatform.task.core.application.service.ReleaseTask;
import dev.processplatform.task.core.application.service.SendTaskFile;
import dev.processplatform.task.core.application.service.ViewTask;
import dev.processplatform.task.core.domain.port.out.Changes;
import dev.processplatform.task.core.domain.port.out.FieldChecker;
import dev.processplatform.task.core.domain.port.out.FormerCandidates;
import dev.processplatform.task.core.domain.port.out.Grants;
import dev.processplatform.task.core.domain.port.out.People;
import dev.processplatform.task.core.domain.port.out.TaskActivities;
import dev.processplatform.task.core.domain.port.out.TaskFileContents;
import dev.processplatform.task.core.domain.port.out.TaskFiles;
import dev.processplatform.task.core.domain.port.out.Tasks;
import dev.processplatform.task.persistence.TableName;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.rest.errors.AccessFailureCounter;
import dev.processplatform.rest.errors.RefusalCounter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

/**
 * WHY: os casos de uso do núcleo não conhecem CDI; aqui eles são montados à
 * mão e entregues ao container. {@code Grants} e {@code People} chegam como
 * proxy do bean de cada requisição, e por isso os casos de uso podem viver a
 * aplicação inteira.
 */
@ApplicationScoped
public class UseCases {

  /** A medida dos pedidos parados porque o access não respondeu. */
  @Produces
  @ApplicationScoped
  AccessFailureCounter accessFailures() {
    MetricLines metrics = MetricLines.ofThisApplication();
    return reason -> metrics.count(MetricLines.ACCESS_UNAVAILABLE, 1,
        Map.of("reason", reason));
  }

  /** A medida dos pedidos que a API responde com erro, por código. */
  @Produces
  @ApplicationScoped
  RefusalCounter refusals() {
    MetricLines metrics = MetricLines.ofThisApplication();
    return refusal -> metrics.count(MetricLines.REQUEST_REFUSALS, 1,
        refusal.properties());
  }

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
  FindEligibleTasks findEligibleTasks(Grants grants, People people) {
    return new FindEligibleTasks(grants, people);
  }

  @Produces
  @ApplicationScoped
  ListTaskActivity listTaskActivity(Grants grants, People people,
      Tasks tasks, TaskActivities activities) {
    return new ListTaskActivity(grants, people, tasks, activities);
  }

  @Produces
  @ApplicationScoped
  ListChanges listChanges(Grants grants, Changes changes, Tasks tasks,
      People people, FormerCandidates formerCandidates) {
    return new ListChanges(grants, changes, tasks, people, formerCandidates,
        new LoggedHiddenChanges(MetricLines.ofThisApplication()));
  }

  /** NOTE: avalia a regra que mostra cada campo do formulário (ADR 0019). */
  @Produces
  @ApplicationScoped
  ExpressionEngine expressionEngine() {
    return new CelExpressionEngine();
  }

  @Produces
  @ApplicationScoped
  FieldChecks fieldChecks(FieldChecker checker) {
    return new FieldChecks(checker, FieldChecks.DEADLINE);
  }

  @Produces
  @ApplicationScoped
  CheckTaskField checkTaskField(Grants grants, People people, Tasks tasks,
      Clock clock, FieldChecks checks, FieldCheckReceipts receipts) {
    return new CheckTaskField(grants, people, tasks, clock, checks, receipts);
  }

  @Produces
  @ApplicationScoped
  DecisionFiles decisionFiles(TaskFiles files, TaskFileContents contents) {
    return new DecisionFiles(files, contents);
  }

  @Produces
  @ApplicationScoped
  DecideTask decideTask(Grants grants, People people, Tasks tasks,
      DecisionFiles files, Clock clock, ExpressionEngine expressions,
      FieldChecks checks) {
    return new DecideTask(grants, people, tasks, files, clock, expressions,
        checks);
  }

  @Produces
  @ApplicationScoped
  SendTaskFile sendTaskFile(Grants grants, People people, Tasks tasks,
      TaskFiles files, TaskFileContents contents, Clock clock) {
    return new SendTaskFile(grants, people, tasks, files, contents, clock);
  }

  @Produces
  @ApplicationScoped
  DownloadTaskFile downloadTaskFile(Grants grants, People people, Tasks tasks,
      TaskFileContents contents) {
    return new DownloadTaskFile(grants, people, tasks, contents);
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

  @Produces
  @ApplicationScoped
  ChangeTaskPriority changeTaskPriority(Grants grants, Tasks tasks,
      Clock clock) {
    return new ChangeTaskPriority(grants, tasks, clock);
  }
}
