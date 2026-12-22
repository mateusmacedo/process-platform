package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.Profile;

/**
 * Um membro do workspace com o nome e o e-mail da pessoa, para quem administra
 * saber de quem se trata.
 *
 * NOTE: o perfil fica vazio quando a pessoa não está mais no cadastro.
 */
public record WorkspaceMember(Membership membership, Profile profile) {

  private static final Profile UNKNOWN = new Profile("", "");

  public WorkspaceMember {
    Objects.requireNonNull(membership, "membership");
    Objects.requireNonNull(profile, "profile");
  }

  /** O membro com o perfil da pessoa, ou vazio, sem ela no cadastro. */
  static WorkspaceMember of(Membership membership, Person person) {
    if (person == null) {
      return new WorkspaceMember(membership, UNKNOWN);
    }
    return new WorkspaceMember(membership, person.profile());
  }
}
