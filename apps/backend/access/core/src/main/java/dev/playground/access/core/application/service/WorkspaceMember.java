package dev.playground.access.core.application.service;

import dev.playground.access.core.domain.model.Membership;
import dev.playground.access.core.domain.model.Profile;
import java.util.Objects;

/**
 * Um membro do workspace com o nome e o e-mail da pessoa, para quem administra
 * saber de quem se trata.
 *
 * NOTE: o perfil fica vazio quando a pessoa não está mais no cadastro.
 */
public record WorkspaceMember(Membership membership, Profile profile) {

  public WorkspaceMember {
    Objects.requireNonNull(membership, "membership");
    Objects.requireNonNull(profile, "profile");
  }
}
