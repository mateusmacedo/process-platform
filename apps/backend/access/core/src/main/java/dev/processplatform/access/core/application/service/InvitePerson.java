package dev.processplatform.access.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.access.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

/**
 * Convida uma pessoa por e-mail para o workspace, com o papel escolhido.
 *
 * <p>
 * NOTE: a pessoa que já tem cadastro entra como membro ativo, sem novo e-mail;
 * quem não tem é criada no provedor, que manda o convite com a senha
 * temporária, e fica como membro pendente até o primeiro acesso. Se o provedor
 * criou a pessoa e a gravação do vínculo falhou, nada é desfeito: o convite já
 * saiu, e convidar de novo a acha pelo e-mail e a inclui sem novo e-mail.
 *
 * <p>
 * WHY: a permissão e o papel são conferidos antes de buscar o e-mail ou chamar
 * o provedor, para quem não gerencia membros não descobrir quem tem cadastro
 * nem disparar um e-mail (ADR 0033).
 */
public final class InvitePerson {

  public record Command(Actor actor, WorkspaceId workspace, String name,
      String email, RoleId role) {

    public Command {
      Objects.requireNonNull(actor, "actor");
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(role, "role");
    }
  }

  private final ResolveGrants resolveGrants;
  private final People people;
  private final Memberships memberships;
  private final PersonProvisioning provisioning;
  private final Clock clock;

  public InvitePerson(ResolveGrants resolveGrants,
      IdentityAdministration identities, People people,
      Memberships memberships, Supplier<PersonId> newPersonId, Clock clock) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.people = Objects.requireNonNull(people, "people");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.provisioning = new PersonProvisioning(identities, people,
        newPersonId);
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<WorkspaceMember> execute(Command command) {
    Objects.requireNonNull(command, "command");
    Set<RoleId> roles = Set.of(command.role());
    return resolveGrants.execute(command.actor(), command.workspace())
        .invoke(grants -> grants.requireAssignable(roles))
        .flatMap(grants -> {
          Profile profile = Profile.forInvitation(command.name(),
              command.email());
          return people.findByEmail(profile.email()).map(Optional::ofNullable)
              .flatMap(found -> found
                  .map(person -> include(grants, person, roles))
                  .orElseGet(() -> invite(grants, profile, roles)));
        });
  }

  private Uni<WorkspaceMember> include(Grants grants, Person person,
      Set<RoleId> roles) {
    return memberships.find(grants.workspace().id(), person.id())
        .invoke(current -> requireNotMember(current != null))
        .invoke(current -> person.requireActive())
        .flatMap(current -> memberships
            .save(grants.newMember(person.id(), roles)))
        .map(saved -> new WorkspaceMember(saved, person.profile()));
  }

  private Uni<WorkspaceMember> invite(Grants grants, Profile profile,
      Set<RoleId> roles) {
    return provisioning.provision(profile, true)
        .flatMap(person -> memberships
            .save(grants.invitedMember(person.id(), roles, clock.instant()))
            .map(saved -> new WorkspaceMember(saved, person.profile())));
  }

  private static void requireNotMember(boolean member) {
    if (member) {
      throw AccessError.alreadyMember("A pessoa já participa deste espaço");
    }
  }
}
