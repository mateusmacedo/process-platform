package dev.processplatform.access.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.access.core.domain.port.out.People;
import dev.processplatform.idempotency.Receipts;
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
  private final Receipts receipts;

  public InvitePerson(ResolveGrants resolveGrants,
      IdentityAdministration identities, People people,
      Memberships memberships, Supplier<PersonId> newPersonId, Clock clock,
      Receipts receipts) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.people = Objects.requireNonNull(people, "people");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.provisioning = new PersonProvisioning(identities, people,
        newPersonId);
    this.clock = Objects.requireNonNull(clock, "clock");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Replayable<WorkspaceMember>> execute(Command command,
      CommandKey key) {
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, command.actor(), key);
    return keyed.run(() -> memberManager(command),
        receipt -> receipt.result(WorkspaceMember.class),
        () -> allowed(command).flatMap(grants -> {
          Profile profile = profileOf(command);
          return people.findByEmail(profile.email()).map(Optional::ofNullable)
              .flatMap(found -> found
                  .map(person -> include(grants, person, command, keyed))
                  .orElseGet(() -> provisioning.invite(profile)
                      .flatMap(person -> include(grants, person, command,
                          keyed))));
        }));
  }

  private Uni<Grants> memberManager(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .invoke(Grants::requireMemberManagement);
  }

  private Uni<Grants> allowed(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .invoke(grants -> grants.requireAssignable(Set.of(command.role())));
  }

  private static Profile profileOf(Command command) {
    return Profile.forInvitation(command.name(), command.email());
  }

  // WHY: quem ainda não entrou pela primeira vez continua pendente, inclusive a
  // pessoa que uma tentativa interrompida registrou antes do vínculo.
  private Uni<WorkspaceMember> include(Grants grants, Person person,
      Command command, KeyedCommand keyed) {
    return requireNotYetMember(grants, person).flatMap(current -> {
      Membership added = added(grants, person, Set.of(command.role()));
      WorkspaceMember kept = WorkspaceMember
          .joined(added.savedAs(added.version() + 1), person);
      return memberships
          .saveGranting(added, added.roles(), keyed.receipt(kept))
          .onFailure(InvitePerson::lostTheWrite)
          .transform(lost -> AccessError.conflict(lost.getMessage()))
          .map(saved -> WorkspaceMember.joined(saved, person));
    });
  }

  // WHY: o convite não leva revisão, então a disputa da gravação continua sendo
  // o conflito que a rota já declara, e não o 412.
  private static boolean lostTheWrite(Throwable failure) {
    return failure instanceof AccessError error
        && error.code() == AccessError.Code.PRECONDITION_FAILED;
  }

  private Membership added(Grants grants, Person person, Set<RoleId> roles) {
    if (person.awaitingFirstLogin()) {
      return grants.invitedMember(person.id(), roles, clock.instant());
    }
    return grants.newMember(person.id(), roles);
  }

  private Uni<Membership> requireNotYetMember(Grants grants, Person person) {
    return memberships.find(grants.workspace().id(), person.id())
        .invoke(current -> requireNotMember(current != null))
        .invoke(current -> person.requireActive());
  }

  private static void requireNotMember(boolean member) {
    if (member) {
      throw AccessError.alreadyMember("A pessoa já participa deste espaço");
    }
  }
}
