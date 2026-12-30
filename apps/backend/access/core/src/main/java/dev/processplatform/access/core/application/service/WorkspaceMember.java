package dev.processplatform.access.core.application.service;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.Profile;

/**
 * Um membro do workspace com o nome e o e-mail da pessoa, para quem administra
 * saber de quem se trata, e com os agrupamentos do diretório em que ela está.
 *
 * NOTE: o perfil fica vazio quando a pessoa não está mais no cadastro.
 */
public record WorkspaceMember(Membership membership, Profile profile,
    List<DirectoryGroup> groups) {

  private static final Profile UNKNOWN = new Profile("", "");

  public WorkspaceMember {
    Objects.requireNonNull(membership, "membership");
    Objects.requireNonNull(profile, "profile");
    groups = List.copyOf(groups);
  }

  /**
   * O membro com o perfil da pessoa, ou vazio, sem ela no cadastro, e com os
   * agrupamentos do workspace que a incluem.
   */
  static WorkspaceMember of(Membership membership, Person person,
      Collection<DirectoryGroup> directory) {
    Profile profile = person == null ? UNKNOWN : person.profile();
    List<DirectoryGroup> groups = directory.stream()
        .filter(group -> group.includes(membership.person())).toList();
    return new WorkspaceMember(membership, profile, groups);
  }

  /** NOTE: quem acabou de entrar no workspace não está em agrupamento. */
  static WorkspaceMember joined(Membership membership, Person person) {
    return new WorkspaceMember(membership, person.profile(), List.of());
  }

  // WHY: a resposta só leva a referência do agrupamento, então o recibo não
  // guarda quem mais está nele.
  WorkspaceMember withoutGroupMembers() {
    return new WorkspaceMember(membership, profile, groups.stream()
        .map(group -> group.changedTo(group.name(), Set.of())).toList());
  }
}
