package dev.processplatform.run.worker.adapters.in.queue;

import dev.processplatform.run.core.application.service.ForwardIntervention;
import dev.processplatform.run.core.domain.model.Intervention;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

/**
 * As três rotas dos comandos internos da API do {@code run}, uma por tipo,
 * sobre a mesma entrega ao motor.
 */
@ApplicationScoped
public class InterventionRoutes {

  @Produces
  @ApplicationScoped
  InboxRoute cancelRequested(ForwardIntervention forwardIntervention) {
    return new InterventionRequestedRoute("run.cancel-requested.v1",
        Intervention.Kind.CANCEL, forwardIntervention);
  }

  @Produces
  @ApplicationScoped
  InboxRoute pauseRequested(ForwardIntervention forwardIntervention) {
    return new InterventionRequestedRoute("run.pause-requested.v1",
        Intervention.Kind.PAUSE, forwardIntervention);
  }

  @Produces
  @ApplicationScoped
  InboxRoute resumeRequested(ForwardIntervention forwardIntervention) {
    return new InterventionRequestedRoute("run.resume-requested.v1",
        Intervention.Kind.RESUME, forwardIntervention);
  }
}
