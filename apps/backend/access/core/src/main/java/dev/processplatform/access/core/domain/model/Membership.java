package dev.processplatform.access.core.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;

import dev.processplatform.access.core.AccessError;

/**
 * NOTE: {@code version} é a versão gravada que foi lida, e zero para um vínculo
 * que ainda não foi gravado; a gravação é recusada se outra chegou antes.
 * {@code invitedAt} é a data do convite e fica {@code null} em quem nunca foi
 * convidada; ela continua gravada depois que o vínculo vira ativo.
 * {@code attributes} são os do diretório do workspace: não dão permissão, e
 * trocar os papéis ou ativar o vínculo não mexe neles.
 * {@code supervisionMark} muda quando a pessoa passa a supervisionar um agente,
 * sem mudar a {@code version}, e é o que impede remover quem passou a
 * supervisionar depois da leitura; {@code null} em quem não foi marcado.
 */
public record Membership(WorkspaceId workspace, PersonId person,
    Set<RoleId> roles, long version, MembershipStatus status,
    Instant invitedAt, MemberAttributes attributes, String supervisionMark) {

  private static final long UNSAVED = 0;

  public Membership {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(person, "person");
    Objects.requireNonNull(roles, "roles");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(attributes, "attributes");
    if (roles.isEmpty()) {
      throw AccessError.invalidInput("O membro precisa de ao menos um papel");
    }
    if (status == MembershipStatus.PENDING) {
      Objects.requireNonNull(invitedAt, "invitedAt");
    }
    roles = Set.copyOf(roles);
  }

  public Membership(WorkspaceId workspace, PersonId person, Set<RoleId> roles,
      long version, MembershipStatus status, Instant invitedAt,
      MemberAttributes attributes) {
    this(workspace, person, roles, version, status, invitedAt, attributes,
        null);
  }

  public Membership(WorkspaceId workspace, PersonId person, Set<RoleId> roles,
      long version) {
    this(workspace, person, roles, version, MembershipStatus.ACTIVE, null,
        MemberAttributes.none());
  }

  public static Membership create(WorkspaceId workspace, PersonId person,
      Set<RoleId> roles) {
    return new Membership(workspace, person, roles, UNSAVED);
  }

  public static Membership invite(WorkspaceId workspace, PersonId person,
      Set<RoleId> roles, Instant invitedAt) {
    return new Membership(workspace, person, roles, UNSAVED,
        MembershipStatus.PENDING, invitedAt, MemberAttributes.none());
  }

  public Membership withRoles(Set<RoleId> newRoles) {
    return new Membership(workspace, person, newRoles, version, status,
        invitedAt, attributes, supervisionMark);
  }

  public Membership withAttributes(MemberAttributes newAttributes) {
    return new Membership(workspace, person, roles, version, status,
        invitedAt, newAttributes, supervisionMark);
  }

  public Membership activated() {
    return new Membership(workspace, person, roles, version,
        MembershipStatus.ACTIVE, invitedAt, attributes, supervisionMark);
  }

  public Membership savedAs(long newVersion) {
    return new Membership(workspace, person, roles, newVersion, status,
        invitedAt, attributes, supervisionMark);
  }

  public boolean pending() {
    return status == MembershipStatus.PENDING;
  }
}
