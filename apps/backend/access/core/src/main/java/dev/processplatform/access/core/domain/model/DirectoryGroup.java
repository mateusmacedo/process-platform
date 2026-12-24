package dev.processplatform.access.core.domain.model;

import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import dev.processplatform.access.core.AccessError;

/**
 * Um agrupamento do diretório do workspace: o grupo, o cargo ou a unidade, com
 * as pessoas dele. Ele diz quem responde pelo trabalho e não dá permissão
 * nenhuma, o que é do {@link Role}.
 *
 * <p>
 * NOTE: {@code version} é a versão gravada que foi lida, e zero para um
 * agrupamento que ainda não foi gravado; a gravação é recusada se outra chegou
 * antes. O tipo não muda depois de criado, porque quem cita o agrupamento o
 * cita pelo tipo e pelo id.
 */
public record DirectoryGroup(GroupId id, GroupKind kind, String name,
    Set<PersonId> members, long version) {

  /**
   * WHY: as pessoas ficam no item do agrupamento, que o banco limita em 400
   * KB; quem quer o workspace inteiro não precisa de agrupamento.
   */
  public static final int MAX_MEMBERS = 1_000;

  private static final long UNSAVED = 0;

  public DirectoryGroup {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(kind, "kind");
    name = DisplayName.require(name, "agrupamento");
    Objects.requireNonNull(members, "members");
    if (members.size() > MAX_MEMBERS) {
      throw AccessError.invalidInput(
          "O agrupamento passa de " + MAX_MEMBERS + " pessoas");
    }
    members = Set.copyOf(members);
  }

  public static DirectoryGroup create(GroupId id, GroupKind kind, String name,
      Set<PersonId> members) {
    return new DirectoryGroup(id, kind, name, members, UNSAVED);
  }

  /**
   * O nome sem espaços nas pontas e sem diferenciar maiúsculas: dois
   * agrupamentos do mesmo tipo não têm o mesmo.
   */
  public String normalizedName() {
    return name.strip().toLowerCase(Locale.ROOT);
  }

  public boolean includes(PersonId person) {
    return members.contains(person);
  }

  public DirectoryGroup changedTo(String newName, Set<PersonId> newMembers) {
    return new DirectoryGroup(id, kind, newName, newMembers, version);
  }

  public DirectoryGroup without(PersonId person) {
    Set<PersonId> remaining = new HashSet<>(members);
    remaining.remove(person);
    return changedTo(name, remaining);
  }

  /**
   * O agrupamento só com quem participa do workspace.
   *
   * <p>
   * WHY: quem sai do workspace sai dos agrupamentos na mesma gravação, mas um
   * agrupamento alterado ao mesmo tempo pode guardar a pessoa; ela não conta.
   */
  public DirectoryGroup among(Set<PersonId> participants) {
    Set<PersonId> present = new HashSet<>(members);
    present.retainAll(participants);
    return changedTo(name, present);
  }

  public DirectoryGroup savedAs(long newVersion) {
    return new DirectoryGroup(id, kind, name, members, newVersion);
  }
}
