package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.AgentFixture.registration;
import static dev.processplatform.access.core.application.service.Keyed.fresh;
import static dev.processplatform.access.core.application.service.Keyed.once;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.READER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static dev.processplatform.access.core.application.service.LegalWorkspace.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.Agent;
import io.smallrye.mutiny.Uni;

class SupervisorRemovalTest {

  private final AgentFixture agents = new AgentFixture();
  private final RemoveMember removeMember = new RemoveMember(
      agents.legal.resolveGrants, agents.legal.memberships,
      agents.legal.groups, agents.legal.agents, agents.legal.receipts);

  @BeforeEach
  void joinCaio() {
    agents.legal.join(CAIO, READER);
  }

  @Test
  void refusesRemovingWhoSupervisesNamingTheAgents() {
    agents.created("Zeta", CAIO);
    agents.created("Alfa", CAIO);

    AccessError refusal = failureOf(removing());

    assertEquals(Code.SUPERVISOR_IN_USE, refusal.code());
    assertEquals("A pessoa supervisiona os agentes: Alfa, Zeta. Defina outra "
        + "supervisora antes de removê-la do espaço", refusal.getMessage());
    assertNotNull(await(agents.legal.memberships.find(ID, CAIO)));
  }

  @Test
  void removesWhoHandedTheAgentOver() {
    Agent agent = agents.created("Triador", CAIO);
    await(agents.updating(ANA, agent.id(), registration("Triador", BIA), 1));

    await(removing());

    assertNull(await(agents.legal.memberships.find(ID, CAIO)));
  }

  @Test
  void refusesARemovalThatRacesTheRegistrationOfAnAgent() {
    agents.legal.agents.afterNextListing(
        () -> agents.creating(ANA, registration("Triador", CAIO)));

    assertFails(Code.PRECONDITION_FAILED, removing());

    assertNotNull(await(agents.legal.memberships.find(ID, CAIO)));
    assertEquals(List.of("Triador"),
        await(agents.list.execute(actor(ANA), ID)).stream()
            .map(found -> found.agent().name())
            .toList());
  }

  private Uni<?> removing() {
    return once(removeMember.execute(actor(BIA), ID, CAIO,
        agents.legal.memberRevision(CAIO), fresh()));
  }
}
