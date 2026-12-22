package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import jakarta.inject.Inject;

@QuarkusTest
class EngineWiringTest {

  @Inject
  WorkflowClient client;

  @Test
  void runsTheVerificationWorkflowOnTheConfiguredTaskQueue() {
    VerificationWorkflow workflow = client.newWorkflowStub(
        VerificationWorkflow.class, WorkflowOptions.newBuilder()
            .setTaskQueue("run-worker").setWorkflowId("wiring-1").build());

    assertEquals("run-worker:wiring", workflow.verify("wiring"));
  }
}
