package dev.processplatform.task.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.task.core.domain.model.Caller;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.WorkspaceGrants;
import dev.processplatform.task.core.domain.model.WorkspaceMember;
import dev.processplatform.task.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

/**
 * Quem pede, como a regra da tarefa o vê: as permissões do pedido e, pela
 * porta {@code People}, os papéis e os agrupamentos (grupos, cargos e
 * unidades) que a pessoa tem agora no workspace.
 *
 * <p>
 * WHY: os papéis e os agrupamentos só mudam a resposta para a tarefa que tem
 * um deles entre os candidatos, e quem distribui as tarefas vê todas; nos
 * outros casos o {@code access} não é consultado outra vez, e o pedido fica só
 * com a consulta das permissões.
 */
final class Callers {

  private final People people;

  Callers(People people) {
    this.people = Objects.requireNonNull(people, "people");
  }

  /** Quem pede, com os papéis e os agrupamentos lidos do access. */
  Uni<Caller> withMembership(WorkspaceGrants granted) {
    return people.member(granted.workspace(), granted.person())
        .map(member -> callerOf(granted, member));
  }

  /** Quem pede para agir na tarefa. */
  Uni<Caller> actingOn(WorkspaceGrants granted, HumanTask task) {
    return answeringFor(granted, List.of(task));
  }

  /**
   * Quem pede, com o que diz por quais das tarefas responde: os papéis e os
   * agrupamentos só quando alguma depende deles.
   */
  Uni<Caller> answeringFor(WorkspaceGrants granted, List<HumanTask> tasks) {
    if (noneDependsOnMembership(tasks)) {
      return Uni.createFrom().item(Caller.of(granted));
    }
    return withMembership(granted);
  }

  /**
   * Quem pede para ver as tarefas: quem as distribui vê todas, sem os papéis
   * nem os agrupamentos.
   */
  Uni<Caller> seeing(WorkspaceGrants granted, List<HumanTask> tasks) {
    Caller caller = Caller.of(granted);
    if (caller.assigns()) {
      return Uni.createFrom().item(caller);
    }
    return answeringFor(granted, tasks);
  }

  /**
   * Quem pede, com o que diz se está entre os candidatos dados: os papéis e os
   * agrupamentos só quando algum depende deles.
   */
  Uni<Caller> among(WorkspaceGrants granted, List<TaskCandidates> groups) {
    for (TaskCandidates candidates : groups) {
      if (candidates.dependOnMembership()) {
        return withMembership(granted);
      }
    }
    return Uni.createFrom().item(Caller.of(granted));
  }

  private static boolean noneDependsOnMembership(List<HumanTask> tasks) {
    for (HumanTask task : tasks) {
      if (task.candidates().dependOnMembership()) {
        return false;
      }
    }
    return true;
  }

  /** Quem já não participa do workspace não tem papel nem agrupamento. */
  private static Caller callerOf(WorkspaceGrants granted,
      WorkspaceMember member) {
    if (member == null) {
      return Caller.of(granted);
    }
    return Caller.of(granted, member);
  }
}
