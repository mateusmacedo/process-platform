package dev.processplatform.run.worker.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.eclipse.microprofile.health.HealthCheckResponse.Status;
import org.junit.jupiter.api.Test;

import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;

class WorkerLifecycleTest {

  @Test
  void isReadyAfterStarting() {
    WorkerLifecycle lifecycle = new WorkerLifecycle();

    lifecycle.started(new StartupEvent());

    assertEquals(Status.UP, lifecycle.call().getStatus());
  }

  @Test
  void isNotReadyWhileStopping() {
    WorkerLifecycle lifecycle = new WorkerLifecycle();

    lifecycle.stopping(new ShutdownEvent());

    assertEquals(Status.DOWN, lifecycle.call().getStatus());
  }
}
