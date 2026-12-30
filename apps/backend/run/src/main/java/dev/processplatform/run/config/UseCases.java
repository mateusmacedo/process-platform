package dev.processplatform.run.config;

import java.util.Map;
import java.time.Clock;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.rest.errors.AccessFailureCounter;
import dev.processplatform.rest.errors.RefusalCounter;
import dev.processplatform.run.core.application.service.CancelMigrationBatch;
import dev.processplatform.run.core.application.service.CreateMigrationPlan;
import dev.processplatform.run.core.application.service.FieldChecks;
import dev.processplatform.run.core.application.service.GetMigrationAnalysis;
import dev.processplatform.run.core.application.service.GetMigrationBatch;
import dev.processplatform.run.core.application.service.GetMigrationPlan;
import dev.processplatform.run.core.application.service.ListChanges;
import dev.processplatform.run.core.application.service.ListChildRuns;
import dev.processplatform.run.core.application.service.ListIncidents;
import dev.processplatform.run.core.application.service.ListRunTimeline;
import dev.processplatform.run.core.application.service.ListRuns;
import dev.processplatform.run.core.application.service.ListStartSubscriptions;
import dev.processplatform.run.core.application.service.RequestAdHocActivity;
import dev.processplatform.run.core.application.service.RequestCancellation;
import dev.processplatform.run.core.application.service.RequestMessage;
import dev.processplatform.run.core.application.service.RequestMigrationAnalysis;
import dev.processplatform.run.core.application.service.RequestPause;
import dev.processplatform.run.core.application.service.RequestResolution;
import dev.processplatform.run.core.application.service.RequestResumption;
import dev.processplatform.run.core.application.service.RequestSignal;
import dev.processplatform.run.core.application.service.StartMigrationBatch;
import dev.processplatform.run.core.application.service.UpdateMigrationPlan;
import dev.processplatform.run.core.application.service.ViewRun;
import dev.processplatform.run.core.domain.port.out.Changes;
import dev.processplatform.run.core.domain.port.out.FieldChecker;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.Incidents;
import dev.processplatform.run.core.domain.port.out.MigrationAnalyses;
import dev.processplatform.run.core.domain.port.out.MigrationBatches;
import dev.processplatform.run.core.domain.port.out.MigrationPlans;
import dev.processplatform.run.core.domain.port.out.MigrationReceipts;
import dev.processplatform.run.core.domain.port.out.MigrationRecords;
import dev.processplatform.run.core.domain.port.out.MigrationRequests;
import dev.processplatform.run.core.domain.port.out.ProcessGraphs;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import dev.processplatform.run.core.domain.port.out.Runs;
import dev.processplatform.run.core.domain.port.out.StartSubscriptions;
import dev.processplatform.run.persistence.TableName;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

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
  TableName tableName(RunConfig config) {
    return new TableName(config.tableName());
  }

  /** NOTE: {@code Singleton}, porque um {@code Clock} do JDK não aceita proxy. */
  @Produces
  @Singleton
  Clock clock() {
    return Clock.systemUTC();
  }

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
  ViewRun viewRun(Grants grants, Runs runs) {
    return new ViewRun(grants, runs);
  }

  @Produces
  @ApplicationScoped
  ListRuns listRuns(Grants grants, Runs runs) {
    return new ListRuns(grants, runs);
  }

  @Produces
  @ApplicationScoped
  ListRunTimeline listRunTimeline(Grants grants, Runs runs,
      RunTimeline timeline) {
    return new ListRunTimeline(grants, runs, timeline);
  }

  @Produces
  @ApplicationScoped
  ListChildRuns listChildRuns(Grants grants, Runs runs) {
    return new ListChildRuns(grants, runs);
  }

  @Produces
  @ApplicationScoped
  ListStartSubscriptions listStartSubscriptions(Grants grants,
      StartSubscriptions subscriptions) {
    return new ListStartSubscriptions(grants, subscriptions);
  }

  @Produces
  @ApplicationScoped
  RequestCancellation requestCancellation(Grants grants, Runs runs,
      Clock clock) {
    return new RequestCancellation(grants, runs, clock);
  }

  @Produces
  @ApplicationScoped
  RequestPause requestPause(Grants grants, Runs runs, Clock clock) {
    return new RequestPause(grants, runs, clock);
  }

  @Produces
  @ApplicationScoped
  RequestSignal requestSignal(Grants grants, Runs runs, Clock clock) {
    return new RequestSignal(grants, runs, clock);
  }

  @Produces
  @ApplicationScoped
  RequestAdHocActivity requestAdHocActivity(Grants grants, Runs runs,
      Clock clock) {
    return new RequestAdHocActivity(grants, runs, clock);
  }

  @Produces
  @ApplicationScoped
  RequestMessage requestMessage(Grants grants, Runs runs, Clock clock) {
    return new RequestMessage(grants, runs, clock);
  }

  @Produces
  @ApplicationScoped
  RequestResumption requestResumption(Grants grants, Runs runs,
      Clock clock) {
    return new RequestResumption(grants, runs, clock);
  }

  @Produces
  @ApplicationScoped
  RequestResolution requestResolution(Grants grants, Runs runs, Clock clock,
      ExpressionEngine expressions, FieldChecks checks) {
    return new RequestResolution(grants, runs, clock, expressions, checks,
        new LoggedCheckReports(MetricLines.ofThisApplication()));
  }

  @Produces
  @ApplicationScoped
  ListChanges listChanges(Grants grants, Changes changes) {
    return new ListChanges(grants, changes);
  }

  @Produces
  @ApplicationScoped
  ListIncidents listIncidents(Grants grants, Incidents incidents) {
    return new ListIncidents(grants, incidents);
  }

  @Produces
  @ApplicationScoped
  CreateMigrationPlan createMigrationPlan(Grants grants, MigrationPlans plans,
      ProcessGraphs graphs, Clock clock, MigrationReceipts receipts) {
    return new CreateMigrationPlan(grants, plans, graphs, receipts,
        clock);
  }

  @Produces
  @ApplicationScoped
  UpdateMigrationPlan updateMigrationPlan(Grants grants, MigrationPlans plans,
      ProcessGraphs graphs, Clock clock, MigrationReceipts receipts) {
    return new UpdateMigrationPlan(grants, plans, graphs, receipts,
        clock);
  }

  @Produces
  @ApplicationScoped
  GetMigrationPlan getMigrationPlan(Grants grants, MigrationPlans plans) {
    return new GetMigrationPlan(grants, plans);
  }

  @Produces
  @ApplicationScoped
  RequestMigrationAnalysis requestMigrationAnalysis(Grants grants,
      MigrationPlans plans, MigrationAnalyses analyses,
      MigrationRequests requests, Clock clock) {
    return new RequestMigrationAnalysis(grants, plans, analyses, requests,
        clock);
  }

  @Produces
  @ApplicationScoped
  GetMigrationAnalysis getMigrationAnalysis(Grants grants,
      MigrationAnalyses analyses) {
    return new GetMigrationAnalysis(grants, analyses);
  }

  @Produces
  @ApplicationScoped
  StartMigrationBatch startMigrationBatch(Grants grants, MigrationPlans plans,
      MigrationAnalyses analyses, MigrationBatches batches,
      MigrationRecords records, MigrationRequests requests, Clock clock) {
    return new StartMigrationBatch(grants, plans, analyses, batches, records,
        requests, clock);
  }

  @Produces
  @ApplicationScoped
  GetMigrationBatch getMigrationBatch(Grants grants, MigrationBatches batches,
      MigrationRecords records) {
    return new GetMigrationBatch(grants, batches, records);
  }

  @Produces
  @ApplicationScoped
  CancelMigrationBatch cancelMigrationBatch(Grants grants,
      MigrationBatches batches, MigrationRecords records,
      MigrationReceipts receipts, Clock clock) {
    return new CancelMigrationBatch(grants, batches, records, receipts,
        clock);
  }
}
