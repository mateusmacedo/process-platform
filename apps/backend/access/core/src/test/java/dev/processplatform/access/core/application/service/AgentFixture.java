package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.Keyed.fresh;
import static dev.processplatform.access.core.application.service.Keyed.once;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.AgentId;
import dev.processplatform.access.core.domain.model.AgentRegistration;
import dev.processplatform.access.core.domain.model.ExpectedRevision;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.SupervisedAgent;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Os casos de uso dos agentes sobre o espaço jurídico, onde a Ana administra o
 * workspace e a Bia só gerencia membros.
 */
class AgentFixture {

  final LegalWorkspace legal = new LegalWorkspace();
  private final AtomicInteger ids = new AtomicInteger();
  final Supervisions supervisions = new Supervisions(legal.memberships,
      legal.people);
  final AgentAdmissions admissions = new AgentAdmissions(supervisions,
      new SampleProfiles());
  final CreateAgent create = new CreateAgent(legal.resolveGrants, admissions,
      legal.agents, () -> new AgentId("a-" + ids.incrementAndGet()),
      legal.receipts, supervisions);
  final UpdateAgent update = new UpdateAgent(legal.resolveGrants, admissions,
      legal.agents, legal.receipts, supervisions);
  final ListAgents list = new ListAgents(legal.resolveGrants, legal.agents,
      supervisions);
  final ViewAgent view = new ViewAgent(legal.resolveGrants, legal.agents,
      supervisions);
  final ViewAgentOperators viewOperators = new ViewAgentOperators(
      legal.resolveGrants, legal.agentOperators);
  final SwitchAgentOperators switchOperators = new SwitchAgentOperators(
      legal.resolveGrants, legal.agentOperators, legal.receipts);

  static AgentRegistration registration(String name, PersonId supervisor) {
    return new AgentRegistration(name, supervisor, SampleProfiles.NAME, 1,
        "anthropic", List.of("reason"), List.of("purpose", "evidence"),
        List.of("contribute"));
  }

  static CreateAgent.Command creation(PersonId author,
      AgentRegistration registration) {
    return new CreateAgent.Command(actor(author), ID, registration);
  }

  Uni<Agent> creating(PersonId author, AgentRegistration registration) {
    return once(create.execute(creation(author, registration), fresh()))
        .map(SupervisedAgent::agent);
  }

  Agent created(String name, PersonId supervisor) {
    return await(creating(ANA, registration(name, supervisor)));
  }

  Uni<Agent> updating(PersonId author, AgentId agent,
      AgentRegistration registration, long revision) {
    return once(update.execute(command(author, ID, agent, registration,
        revision), fresh())).map(SupervisedAgent::agent);
  }

  static UpdateAgent.Command command(PersonId author, WorkspaceId workspace,
      AgentId agent, AgentRegistration registration, long revision) {
    return new UpdateAgent.Command(actor(author), workspace, agent,
        registration, new ExpectedRevision(revision));
  }
}
