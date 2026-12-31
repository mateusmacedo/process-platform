package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.READER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.SupervisedAgent;
import dev.processplatform.access.core.domain.model.SupervisorStatus;

class SupervisionTest {

  private final AgentFixture agents = new AgentFixture();

  @Test
  void showsAnActiveSupervisorInTheListAndInTheRecord() {
    Agent agent = agents.created("Triador", BIA);

    assertEquals(SupervisorStatus.ACTIVE, listed());
    assertEquals(SupervisorStatus.ACTIVE, await(
        agents.view.execute(actor(ANA), ID, agent.id())).supervisorStatus());
  }

  @Test
  void showsASupervisorWhoseAccountWasDeactivatedAfterwards() {
    agents.created("Triador", BIA);
    await(agents.legal.people.changeActive(BIA, false));

    assertEquals(SupervisorStatus.INACTIVE, listed());
  }

  @Test
  void showsASupervisorWithAPendingInvitation() {
    await(agents.legal.memberships.save(Membership.invite(ID, CAIO,
        Set.of(READER), Instant.EPOCH)));

    assertEquals(SupervisorStatus.PENDING, statusOf(CAIO));
  }

  @Test
  void showsASupervisorWhoIsNoLongerInTheWorkspace() {
    assertEquals(SupervisorStatus.ABSENT,
        statusOf(new PersonId("p-nobody")));
  }

  @Test
  void listsNothingForAWorkspaceWithoutAgents() {
    assertEquals(List.of(), await(agents.list.execute(actor(ANA), ID)));
  }

  private SupervisorStatus listed() {
    return await(agents.list.execute(actor(ANA), ID)).get(0)
        .supervisorStatus();
  }

  private SupervisorStatus statusOf(PersonId supervisor) {
    Agent agent = agents.created("Triador", BIA);
    Agent supervised = new Agent(agent.id(), agent.name(), supervisor,
        agent.profile(), agent.provider(), agent.scope(), agent.status(),
        agent.version());

    List<SupervisedAgent> found = await(
        agents.supervisions.of(ID, List.of(supervised)));

    return found.get(0).supervisorStatus();
  }
}
