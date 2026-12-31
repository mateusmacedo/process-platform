package dev.processplatform.access.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.access.core.domain.model.ExpectedRevision;
import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Agents;
import dev.processplatform.access.core.domain.port.out.Groups;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.idempotency.Receipts;
import io.smallrye.mutiny.Uni;

/**
 * Tira a pessoa do workspace e dos agrupamentos dele, de uma vez, e devolve os
 * agrupamentos que ela deixou, já sem ela.
 *
 * <p>
 * NOTE: quem supervisiona um agente não sai até o agente ter outra supervisora.
 * A recusa lê os agentes depois do vínculo, e a marca de supervisão lida nele
 * recusa a remoção se a pessoa passar a supervisionar antes da gravação.
 */
public final class RemoveMember {

  private final ResolveGrants resolveGrants;
  private final Memberships memberships;
  private final Groups groups;
  private final Agents agents;
  private final Receipts receipts;

  public RemoveMember(ResolveGrants resolveGrants, Memberships memberships,
      Groups groups, Agents agents, Receipts receipts) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.groups = Objects.requireNonNull(groups, "groups");
    this.agents = Objects.requireNonNull(agents, "agents");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  /** NOTE: a repetição não devolve os agrupamentos: o recibo não os guarda. */
  public Uni<Replayable<List<DirectoryGroup>>> execute(
      Actor actor, WorkspaceId workspace, PersonId person,
      ExpectedRevision revision, CommandKey key) {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(person, "person");
    Objects.requireNonNull(revision, "revision");
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, actor, key);
    return keyed.runWithoutResponse(
        () -> removable(actor, workspace, person)
            .invoke(member -> revision.requireMatches(member.version(),
                "O membro"))
            .call(this::requireSupervisingNoAgent)
            .flatMap(member -> left(member).flatMap(left -> memberships
                .remove(member, left, keyed.receipt(null))
                .replaceWith(left))));
  }

  // WHY: o members:manage vem antes de buscar o membro, para quem não gerencia
  // membros não descobrir quem participa por este caminho (ADR 0033). Ele basta
  // também para os agrupamentos: a pessoa sai deles porque saiu do workspace.
  private Uni<Membership> removable(Actor actor, WorkspaceId workspace,
      PersonId person) {
    return resolveGrants.execute(actor, workspace)
        .invoke(Grants::requireMemberManagement)
        .flatMap(grants -> memberships.find(workspace, person).onItem()
            .ifNull()
            .failWith(() -> AccessError.notFound("Membro não encontrado"))
            .invoke(grants::requireRemovable));
  }

  private Uni<Void> requireSupervisingNoAgent(Membership member) {
    return agents.in(member.workspace())
        .invoke(found -> requireNoneSupervisedBy(member.person(), found))
        .replaceWithVoid();
  }

  private static void requireNoneSupervisedBy(PersonId person,
      List<Agent> found) {
    List<String> names = found.stream()
        .filter(agent -> agent.supervisedBy(person)).map(Agent::name).sorted()
        .toList();
    if (!names.isEmpty()) {
      throw AccessError.supervisorInUse("A pessoa supervisiona os agentes: "
          + String.join(", ", names)
          + ". Defina outra supervisora antes de removê-la do espaço");
    }
  }

  private Uni<List<DirectoryGroup>> left(Membership member) {
    return groups.in(member.workspace())
        .map(directory -> leftBy(member.person(), directory));
  }

  private static List<DirectoryGroup> leftBy(PersonId person,
      List<DirectoryGroup> directory) {
    return directory.stream().filter(group -> group.includes(person))
        .map(group -> group.without(person)).toList();
  }
}
