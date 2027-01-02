package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.AgentFixture.command;
import static dev.processplatform.access.core.application.service.AgentFixture.registration;
import static dev.processplatform.access.core.application.service.Keyed.fresh;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.READER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.AgentId;
import dev.processplatform.access.core.domain.model.SupervisedAgent;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;

class AgentChangesTest {

  private static final WorkspaceId SALES = new WorkspaceId("w-sales");

  private final AgentFixture agents = new AgentFixture();

  @Test
  void replacesTheWholeRegistrationKeepingTheStatus() {
    Agent agent = agents.created("Triador", BIA);

    Agent changed = await(agents.updating(ANA, agent.id(),
        registration("Revisor", ANA), agent.version()));

    assertEquals("Revisor", changed.name());
    assertEquals(ANA, changed.supervisor());
    assertEquals(agent.status(), changed.status());
    assertEquals(2, changed.version());
    assertNotNull(await(agents.legal.memberships.find(ID, ANA))
        .supervisionMark());
  }

  @Test
  void keepsTheNameOfTheAgentItself() {
    Agent agent = agents.created("Triador", BIA);

    Agent changed = await(agents.updating(ANA, agent.id(),
        registration("triador", BIA), agent.version()));

    assertEquals("triador", changed.name());
  }

  @Test
  void refusesAStaleRevision() {
    Agent agent = agents.created("Triador", BIA);
    await(agents.updating(ANA, agent.id(), registration("Revisor", BIA), 1));

    assertFails(Code.PRECONDITION_FAILED, agents.updating(ANA, agent.id(),
        registration("Outro", BIA), agent.version()));
  }

  @Test
  void repeatsTheFirstAnswerForTheSameKey() {
    Agent agent = agents.created("Triador", BIA);
    UpdateAgent.Command command = command(ANA, ID, agent.id(),
        registration("Revisor", BIA), agent.version());
    CommandKey key = fresh();

    Replayable<SupervisedAgent> first = await(
        agents.update.execute(command, key));
    Replayable<SupervisedAgent> second = await(
        agents.update.execute(command, key));

    assertTrue(second.replayed());
    assertEquals(first.value(), second.value());
  }

  @Test
  void reportsAnUnknownAgent() {
    assertFails(Code.NOT_FOUND, agents.updating(ANA, new AgentId("a-9"),
        registration("Triador", BIA), 1));
    assertFails(Code.NOT_FOUND,
        agents.view.execute(actor(ANA), ID, new AgentId("a-9")));
  }

  @Test
  void hidesTheAgentOfAnotherWorkspace() {
    await(agents.legal.workspaces.create(new Workspace(SALES, "Vendas"),
        Role.administrator(LegalWorkspace.ADMIN)));
    await(agents.legal.memberships.save(
        dev.processplatform.access.core.domain.model.Membership.create(SALES,
            ANA, java.util.Set.of(LegalWorkspace.ADMIN))));
    Agent agent = agents.created("Triador", BIA);

    assertFails(Code.NOT_FOUND,
        agents.view.execute(actor(ANA), SALES, agent.id()));
    assertFails(Code.NOT_FOUND,
        Keyed.once(agents.update.execute(command(ANA, SALES, agent.id(),
            registration("Outro", ANA), agent.version()), fresh())));
  }

  @Test
  void showsTheFullRegistrationOnlyToWhoAdministers() {
    Agent agent = agents.created("Triador", BIA);

    assertEquals(agent,
        await(agents.view.execute(actor(ANA), ID, agent.id())).agent());
    assertFails(Code.FORBIDDEN,
        agents.view.execute(actor(BIA), ID, agent.id()));
    assertFails(Code.FORBIDDEN, agents.updating(BIA, agent.id(),
        registration("Outro", BIA), agent.version()));
  }

  @Test
  void refusesToRenameToTheNameOfAnotherAgent() {
    agents.created("Triador", BIA);
    Agent other = agents.created("Revisor", BIA);

    assertFails(Code.AGENT_NAME_TAKEN, agents.updating(ANA, other.id(),
        registration("triador", BIA), other.version()));
  }

  @Test
  void listsByNameForAnyMember() {
    agents.legal.join(CAIO, READER);
    agents.created("zeta", BIA);
    agents.created("Alfa", BIA);

    assertEquals(List.of("Alfa", "zeta"),
        await(agents.list.execute(actor(CAIO), ID)).stream()
            .map(found -> found.agent().name())
            .toList());
  }

  @Test
  void deniesEverythingInADeletedWorkspace() {
    Agent agent = agents.created("Triador", BIA);
    LegalWorkspace legal = agents.legal;
    await(Keyed.once(new DeleteWorkspace(legal.resolveGrants,
        legal.workspaces, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC),
        legal.receipts)
        .execute(new DeleteWorkspace.Command(LegalWorkspace.ROOT, ID,
            "request-1", legal.workspaceRevision(ID)), fresh())));

    assertFails(Code.NOT_FOUND,
        agents.view.execute(LegalWorkspace.ROOT, ID, agent.id()));
    assertFails(Code.NOT_FOUND, agents.list.execute(actor(ANA), ID));
  }

  @Test
  void refusesToListForWhoIsNotAMember() {
    assertFails(Code.FORBIDDEN, agents.list.execute(actor(CAIO), ID));
  }
}
