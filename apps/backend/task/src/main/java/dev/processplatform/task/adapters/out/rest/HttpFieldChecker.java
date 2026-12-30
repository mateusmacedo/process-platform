package dev.processplatform.task.adapters.out.rest;

import java.util.List;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;

import dev.processplatform.field.check.client.ActivityWorkerClient;
import dev.processplatform.field.check.client.FieldCheckCalls;
import dev.processplatform.field.check.client.FieldCheckLimited;
import dev.processplatform.process.graph.domain.model.FieldVerdict;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.port.out.FieldChecker;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/** Confere os valores da tarefa pelo {@code activity-worker}. */
@ApplicationScoped
public class HttpFieldChecker implements FieldChecker {

  private static final Logger LOG = Logger.getLogger(HttpFieldChecker.class);

  private final FieldCheckCalls calls;

  HttpFieldChecker(@RestClient ActivityWorkerClient worker) {
    this.calls = new FieldCheckCalls(worker, LOG, "taskId");
  }

  @Override
  public Uni<FieldVerdict> check(Request request) {
    FieldCheckCalls.Caller caller = new FieldCheckCalls.Caller(
        request.workspace().value(), request.task().value(),
        request.person().value());
    return calls
        .one(caller, request.field().fieldId(), request.field(),
            request.purpose().value())
        .onFailure(FieldCheckLimited.class)
        .transform(limited -> TaskError.tooManyChecks(limited.getMessage()));
  }

  @Override
  public Uni<List<FieldVerdict>> checkAll(Batch batch) {
    FieldCheckCalls.Caller caller = new FieldCheckCalls.Caller(
        batch.workspace().value(), batch.task().value(),
        batch.person().value());
    return calls.batch(caller, batch.fields(), batch.cells())
        .onFailure(FieldCheckLimited.class)
        .transform(limited -> TaskError.tooManyChecks(limited.getMessage()));
  }
}
