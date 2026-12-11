package dev.playground.run.worker.config;

import dev.playground.run.core.application.service.ApplyEngineResult;
import dev.playground.run.core.application.service.ConfirmMilestone;
import dev.playground.run.core.application.service.DeliverDecision;
import dev.playground.run.core.application.service.ForwardIntervention;
import dev.playground.run.core.application.service.ProjectRunEffects;
import dev.playground.run.core.application.service.ReconcileRun;
import dev.playground.run.core.application.service.RecordRunStart;
import dev.playground.run.core.application.service.RejectDecision;
import dev.playground.run.core.domain.port.out.ExecutionEngine;
import dev.playground.run.core.domain.port.out.ProcessVersions;
import dev.playground.run.core.domain.port.out.RunTimeline;
import dev.playground.run.core.domain.port.out.Runs;
import dev.playground.run.persistence.TableName;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.time.Clock;

/**
 * A raiz de composição do worker: os casos de uso do {@code run-core} que a
 * fila de entrada, as atividades do workflow e o reconciliador chamam, sobre
 * a projeção da {@code run-persistence}, o motor e a consulta ao
 * {@code process}.
 */
@ApplicationScoped
public class UseCases {

  /** NOTE: {@code Singleton}, porque um record não aceita proxy. */
  @Produces
  @Singleton
  TableName tableName(ProjectionSettings settings) {
    return new TableName(settings.tableName());
  }

  /** NOTE: {@code Singleton}, porque um {@code Clock} do JDK não aceita proxy. */
  @Produces
  @Singleton
  Clock clock() {
    return Clock.systemUTC();
  }

  @Produces
  @Singleton
  RecordRunStart recordRunStart(Runs runs, ProcessVersions versions,
      ExecutionEngine engine, Clock clock) {
    return new RecordRunStart(runs, versions, engine, clock);
  }

  @Produces
  @Singleton
  DeliverDecision deliverDecision(Runs runs, RunTimeline timeline,
      ExecutionEngine engine, Clock clock) {
    return new DeliverDecision(runs, timeline, engine, clock);
  }

  @Produces
  @Singleton
  ConfirmMilestone confirmMilestone(Runs runs, ExecutionEngine engine) {
    return new ConfirmMilestone(runs, engine);
  }

  @Produces
  @Singleton
  ProjectRunEffects projectRunEffects(Runs runs, Clock clock) {
    return new ProjectRunEffects(runs, clock);
  }

  @Produces
  @Singleton
  ApplyEngineResult applyEngineResult(Runs runs, Clock clock) {
    return new ApplyEngineResult(runs, clock);
  }

  @Produces
  @Singleton
  RejectDecision rejectDecision(Runs runs, Clock clock) {
    return new RejectDecision(runs, clock);
  }

  @Produces
  @Singleton
  ForwardIntervention forwardIntervention(Runs runs,
      ExecutionEngine engine, Clock clock) {
    return new ForwardIntervention(runs, engine, clock);
  }

  @Produces
  @Singleton
  ReconcileRun reconcileRun(Runs runs, ExecutionEngine engine, Clock clock) {
    return new ReconcileRun(runs, engine, clock);
  }
}
