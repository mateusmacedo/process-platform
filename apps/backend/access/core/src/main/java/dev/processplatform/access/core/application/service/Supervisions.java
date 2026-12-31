package dev.processplatform.access.core.application.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.SupervisedAgent;
import dev.processplatform.access.core.domain.model.SupervisorStatus;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.access.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

/** A situação atual das supervisoras dos agentes de um workspace. */
public final class Supervisions {

  private static final int CONCURRENCY = 4;

  private final Memberships memberships;
  private final People people;

  public Supervisions(Memberships memberships, People people) {
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.people = Objects.requireNonNull(people, "people");
  }

  Uni<SupervisorStatus> of(WorkspaceId workspace, PersonId supervisor) {
    return memberships.find(workspace, supervisor)
        .flatMap(membership -> statusOf(supervisor, membership));
  }

  Uni<SupervisedAgent> of(WorkspaceId workspace, Agent agent) {
    return of(workspace, agent.supervisor())
        .map(status -> new SupervisedAgent(agent, status));
  }

  Uni<Replayable<SupervisedAgent>> of(WorkspaceId workspace,
      Replayable<Agent> answer) {
    return of(workspace, answer.value())
        .map(agent -> new Replayable<>(agent, answer.replayed()));
  }

  /** NOTE: lê os vínculos uma vez e cada supervisora uma vez só. */
  Uni<List<SupervisedAgent>> of(WorkspaceId workspace, List<Agent> agents) {
    if (agents.isEmpty()) {
      return Uni.createFrom().item(List.of());
    }
    return memberships.in(workspace)
        .flatMap(members -> statuses(agents, members))
        .map(statuses -> agents.stream()
            .map(agent -> new SupervisedAgent(agent,
                statuses.get(agent.supervisor())))
            .toList());
  }

  private Uni<Map<PersonId, SupervisorStatus>> statuses(List<Agent> agents,
      List<Membership> members) {
    Map<PersonId, Membership> byPerson = new HashMap<>();
    members.forEach(member -> byPerson.put(member.person(), member));
    List<PersonId> supervisors = agents.stream().map(Agent::supervisor)
        .distinct().toList();
    List<Uni<SupervisorStatus>> lookups = supervisors.stream()
        .map(supervisor -> statusOf(supervisor, byPerson.get(supervisor)))
        .toList();
    return Uni.join().all(lookups).usingConcurrencyOf(CONCURRENCY)
        .andFailFast().map(found -> paired(supervisors, found));
  }

  private static Map<PersonId, SupervisorStatus> paired(
      List<PersonId> supervisors, List<SupervisorStatus> statuses) {
    Map<PersonId, SupervisorStatus> paired = new HashMap<>();
    for (int index = 0; index < supervisors.size(); index++) {
      paired.put(supervisors.get(index), statuses.get(index));
    }
    return paired;
  }

  private Uni<SupervisorStatus> statusOf(PersonId supervisor,
      Membership membership) {
    if (membership == null || membership.pending()) {
      return Uni.createFrom()
          .item(SupervisorStatus.of(membership, null));
    }
    return people.find(supervisor)
        .map(person -> SupervisorStatus.of(membership, person));
  }
}
