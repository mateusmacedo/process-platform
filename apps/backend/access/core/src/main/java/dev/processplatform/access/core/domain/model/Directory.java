package dev.processplatform.access.core.domain.model;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * O diretório de um workspace, lido de uma vez: quem participa, os papéis e os
 * agrupamentos, já só com quem participa.
 */
public record Directory(List<Membership> memberships, List<Role> roles,
    List<DirectoryGroup> groups) {

  public Directory {
    memberships = List.copyOf(memberships);
    roles = List.copyOf(roles);
    Set<PersonId> participants = memberships.stream().map(Membership::person)
        .collect(Collectors.toSet());
    groups = groups.stream().map(group -> group.among(participants)).toList();
  }

  public boolean includes(PersonId person) {
    return memberships.stream()
        .anyMatch(membership -> membership.person().equals(person));
  }

  /**
   * O que a referência acha, com {@code people} trazendo, pelo texto citado,
   * cada pessoa do workspace que pode agir.
   *
   * <p>
   * NOTE: sem recorte, o papel e o agrupamento continuam sendo citados pelo
   * id, e quem está neles é conferido na hora de assumir a tarefa; com recorte,
   * o resultado são pessoas, em ordem de id.
   */
  public DirectoryResolution resolve(DirectoryReference reference,
      Map<String, PersonId> people) {
    Set<String> ids = new LinkedHashSet<>();
    boolean allKnown = true;
    for (String value : reference.values()) {
      List<String> found = idsOf(reference.kind(), value, people);
      allKnown = allKnown && !found.isEmpty();
      ids.addAll(found);
    }
    if (reference.sameUnitAs() == null) {
      return resolution(reference.kind(), ids, allKnown);
    }
    PersonId anchor = people.get(reference.sameUnitAs());
    if (anchor == null) {
      return DirectoryResolution.partial(ReferenceKind.PERSON, List.of());
    }
    return resolution(ReferenceKind.PERSON,
        inTheUnitsOf(anchor, reference.kind(), ids), allKnown);
  }

  private static DirectoryResolution resolution(ReferenceKind kind,
      Collection<String> ids, boolean allKnown) {
    return allKnown
        ? DirectoryResolution.complete(kind, ids)
        : DirectoryResolution.partial(kind, ids);
  }

  private List<String> idsOf(ReferenceKind kind, String value,
      Map<String, PersonId> people) {
    return switch (kind) {
      case PERSON -> Stream.ofNullable(people.get(value)).map(PersonId::value)
          .toList();
      case ROLE -> roles.stream()
          .filter(role -> cites(value, role.id().value(), role.name()))
          .map(role -> role.id().value()).toList();
      case GROUP, POSITION, UNIT -> groups.stream().filter(kind::names)
          .filter(group -> cites(value, group.id().value(), group.name()))
          .map(group -> group.id().value()).toList();
    };
  }

  private static boolean cites(String value, String id, String name) {
    return value.equals(id) || value.toLowerCase(Locale.ROOT)
        .equals(name.strip().toLowerCase(Locale.ROOT));
  }

  private List<String> inTheUnitsOf(PersonId anchor, ReferenceKind kind,
      Set<String> ids) {
    Set<PersonId> colleagues = groups.stream()
        .filter(ReferenceKind.UNIT::names)
        .filter(unit -> unit.includes(anchor))
        .flatMap(unit -> unit.members().stream()).collect(Collectors.toSet());
    return peopleOf(kind, ids).filter(colleagues::contains)
        .map(PersonId::value).distinct().sorted().toList();
  }

  private Stream<PersonId> peopleOf(ReferenceKind kind, Set<String> ids) {
    return switch (kind) {
      case PERSON -> ids.stream().map(PersonId::new);
      case ROLE -> memberships.stream()
          .filter(membership -> membership.roles().stream()
              .anyMatch(role -> ids.contains(role.value())))
          .map(Membership::person);
      case GROUP, POSITION, UNIT -> groups.stream().filter(kind::names)
          .filter(group -> ids.contains(group.id().value()))
          .flatMap(group -> group.members().stream());
    };
  }
}
