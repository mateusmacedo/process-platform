package dev.processplatform.access.core.domain.model;

import java.util.Objects;

/** O agente como é lido: com a situação atual de quem o supervisiona. */
public record SupervisedAgent(Agent agent, SupervisorStatus supervisorStatus) {

  public SupervisedAgent {
    Objects.requireNonNull(agent, "agent");
    Objects.requireNonNull(supervisorStatus, "supervisorStatus");
  }
}
