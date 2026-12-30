package dev.processplatform.run.adapters.out.rest;

import java.util.List;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;

import dev.processplatform.field.check.client.ActivityWorkerClient;
import dev.processplatform.field.check.client.FieldCheckCalls;
import dev.processplatform.field.check.client.FieldCheckLimited;
import dev.processplatform.process.graph.domain.model.FieldVerdict;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.port.out.FieldChecker;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/** Confere os valores da resolução pelo {@code activity-worker}. */
@ApplicationScoped
public class HttpFieldChecker implements FieldChecker {

  private static final Logger LOG = Logger.getLogger(HttpFieldChecker.class);

  private final FieldCheckCalls calls;

  HttpFieldChecker(@RestClient ActivityWorkerClient worker) {
    this.calls = new FieldCheckCalls(worker, LOG, "runId");
  }

  @Override
  public Uni<List<FieldVerdict>> checkAll(Batch batch) {
    FieldCheckCalls.Caller caller = new FieldCheckCalls.Caller(
        batch.workspace().value(), batch.run().value(), batch.person().value());
    return calls.batch(caller, batch.values(), batch.cells())
        .onFailure(FieldCheckLimited.class)
        .transform(limited -> RunError.tooManyChecks(limited.getMessage()));
  }
}
