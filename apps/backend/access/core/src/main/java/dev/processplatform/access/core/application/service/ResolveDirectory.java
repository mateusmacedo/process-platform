package dev.processplatform.access.core.application.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Directory;
import dev.processplatform.access.core.domain.model.DirectoryReference;
import dev.processplatform.access.core.domain.model.DirectoryResolution;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Groups;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.access.core.domain.port.out.People;
import dev.processplatform.access.core.domain.port.out.Roles;
import dev.processplatform.access.core.domain.port.out.Workspaces;
import io.smallrye.mutiny.Uni;

/**
 * Acha no diretório de um workspace quem as referências de uma tarefa apontam,
 * para o motor dizer ao serviço de tarefas quem pode assumi-la.
 *
 * <p>
 * NOTE: não recebe quem pede, porque é o motor que consulta, sem pessoa; a
 * entrada confere que o token é o dele. Emite uma resposta por referência, na
 * mesma ordem.
 */
public final class ResolveDirectory {

  // WHY: cada pessoa custa uma leitura; o teto evita disparar todas de uma vez.
  private static final int CONCURRENCY = 4;
  private static final String EMAIL_SIGN = "@";

  private final Workspaces workspaces;
  private final Roles roles;
  private final Memberships memberships;
  private final Groups groups;
  private final People people;

  public ResolveDirectory(Workspaces workspaces, Roles roles,
      Memberships memberships, Groups groups, People people) {
    this.workspaces = Objects.requireNonNull(workspaces, "workspaces");
    this.roles = Objects.requireNonNull(roles, "roles");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.groups = Objects.requireNonNull(groups, "groups");
    this.people = Objects.requireNonNull(people, "people");
  }

  public Uni<List<DirectoryResolution>> execute(WorkspaceId workspace,
      List<DirectoryReference> references) {
    List<String> cited = references.stream()
        .flatMap(DirectoryReference::peopleCited).distinct().toList();
    return workspaces.find(workspace).onItem().ifNull()
        .failWith(() -> AccessError.notFound("Workspace não encontrado"))
        .flatMap(found -> directoryOf(workspace))
        .flatMap(directory -> whoCanAct(directory, cited)
            .map(able -> references.stream()
                .map(reference -> directory.resolve(reference, able)).toList())
            .flatMap(resolved -> withoutInactive(directory, resolved)));
  }

  private Uni<Directory> directoryOf(WorkspaceId workspace) {
    return Uni.combine().all().unis(memberships.in(workspace),
        roles.in(workspace), groups.in(workspace)).with(Directory::new);
  }

  /**
   * WHY: a pessoa desativada continua nos agrupamentos, porque pode voltar,
   * mas não age enquanto isso: a tarefa que fosse só dela ficaria parada.
   */
  private Uni<List<DirectoryResolution>> withoutInactive(Directory directory,
      List<DirectoryResolution> resolved) {
    List<String> found = resolved.stream()
        .filter(DirectoryResolution::ofPeople)
        .flatMap(resolution -> resolution.ids().stream()).distinct().toList();
    return whoCanAct(directory, found).map(able -> resolved.stream()
        .map(resolution -> resolution.ofPeople()
            ? resolution.among(able.keySet())
            : resolution)
        .toList());
  }

  /** As pessoas ativas que participam do workspace, pelo texto citado. */
  private Uni<Map<String, PersonId>> whoCanAct(Directory directory,
      Collection<String> cited) {
    if (cited.isEmpty()) {
      return Uni.createFrom().item(Map.of());
    }
    Function<String, Uni<Cited>> read = text -> personCitedAs(text)
        .map(person -> new Cited(text, person));
    return Uni.join().all(cited.stream().map(read).toList())
        .usingConcurrencyOf(CONCURRENCY).andFailFast()
        .map(all -> all.stream().filter(one -> one.canActIn(directory))
            .collect(Collectors.toMap(Cited::text, one -> one.person().id())));
  }

  private Uni<Person> personCitedAs(String text) {
    return text.contains(EMAIL_SIGN)
        ? people.findByEmail(text)
        : people.find(new PersonId(text));
  }

  /** NOTE: {@code person} é {@code null} quando ninguém é citado assim. */
  private record Cited(String text, Person person) {

    boolean canActIn(Directory directory) {
      return person != null && person.active()
          && directory.includes(person.id());
    }
  }
}
