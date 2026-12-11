package dev.playground.run.worker.adapters.in.queue;

import dev.playground.run.core.application.service.ForwardIntervention;
import dev.playground.run.core.domain.model.Intervention;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

/**
 * As três rotas dos comandos internos da API do {@code run}, uma por tipo,
 * sobre a mesma entrega ao motor.
 */
@ApplicationScoped
public class InterventionRoutes {

  @Produces
  @Singleton
  InboxRoute cancelRequested(ForwardIntervention forwardIntervention) {
    return new InterventionRequestedRoute("run.cancel-requested.v1",
        Intervention.Kind.CANCEL, forwardIntervention);
  }

  @Produces
  @Singleton
  InboxRoute pauseRequested(ForwardIntervention forwardIntervention) {
    return new InterventionRequestedRoute("run.pause-requested.v1",
        Intervention.Kind.PAUSE, forwardIntervention);
  }

  @Produces
  @Singleton
  InboxRoute resumeRequested(ForwardIntervention forwardIntervention) {
    return new InterventionRequestedRoute("run.resume-requested.v1",
        Intervention.Kind.RESUME, forwardIntervention);
  }
}
