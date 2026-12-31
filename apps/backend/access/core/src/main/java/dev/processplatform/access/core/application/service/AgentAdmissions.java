package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.AgentRegistration;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.SupervisorStatus;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.agent.profiles.domain.model.AgentProfile;
import dev.processplatform.agent.profiles.domain.port.out.AgentProfiles;
import io.smallrye.mutiny.Uni;

/**
 * O que um cadastro de agente precisa encontrar fora dele: a supervisora, que é
 * membro ativo com a conta ativa, e a versão do perfil no catálogo.
 */
public final class AgentAdmissions {

  private static final String SUPERVISOR = "A supervisora precisa ser membro "
      + "ativo do espaço, com a conta ativa";

  private final Supervisions supervisions;
  private final AgentProfiles profiles;

  public AgentAdmissions(Supervisions supervisions, AgentProfiles profiles) {
    this.supervisions = Objects.requireNonNull(supervisions, "supervisions");
    this.profiles = Objects.requireNonNull(profiles, "profiles");
  }

  Uni<AgentProfile> admit(WorkspaceId workspace, AgentRegistration asked) {
    return requireSupervisor(workspace, asked.supervisor())
        .map(status -> profileOf(asked));
  }

  private Uni<SupervisorStatus> requireSupervisor(WorkspaceId workspace,
      PersonId supervisor) {
    return supervisions.of(workspace, supervisor).invoke(status -> {
      if (!status.canSupervise()) {
        throw AccessError.invalidField("supervisorId", SUPERVISOR);
      }
    });
  }

  private AgentProfile profileOf(AgentRegistration asked) {
    return profiles.find(asked.profileName(), asked.profileVersion())
        .orElseThrow(() -> AccessError.invalidField("profile",
            "O perfil ou a versão não existe no catálogo"));
  }
}
