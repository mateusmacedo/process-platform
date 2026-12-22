package dev.processplatform.task.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.model.WorkspaceMember;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;

class AccessPeopleTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final PersonId BRUNO = new PersonId("p-bruno");
  private static final PersonId CARLA = new PersonId("p-carla");
  private static final Duration PATIENCE = Duration.ofSeconds(5);

  private final AccessClient access = mock(AccessClient.class);
  private final JsonWebToken token = mock(JsonWebToken.class);
  private final AccessPeople people = new AccessPeople(access, token);

  @BeforeEach
  void signIn() {
    when(token.getRawToken()).thenReturn("token-ana");
  }

  private void answer(Uni<AccessClient.Member> response) {
    when(access.member(anyString(), anyString(), anyString()))
        .thenReturn(response);
  }

  private static WorkspaceMember await(Uni<WorkspaceMember> pending) {
    return pending.await().atMost(PATIENCE);
  }

  @Test
  void answersTheMemberWithTheRolesTheAccessKnows() {
    answer(Uni.createFrom().item(new AccessClient.Member("p-bruno",
        List.of("role-buyers", "role-lawyers"))));

    WorkspaceMember found = await(people.member(LEGAL, BRUNO));

    assertEquals(new WorkspaceMember(LEGAL, BRUNO, Set.of(
        new RoleId("role-buyers"), new RoleId("role-lawyers"))), found);
  }

  @Test
  void readsAMemberWithoutRolesAsAMemberWithNoRole() {
    answer(Uni.createFrom().item(new AccessClient.Member("p-bruno", null)));

    assertEquals(Set.of(), await(people.member(LEGAL, BRUNO)).roles());
  }

  @Test
  void asksWithTheBearerOfThePersonWhoCalledOncePerPerson() {
    answer(Uni.createFrom().item(new AccessClient.Member("p-bruno",
        List.of())));

    await(people.member(LEGAL, BRUNO));
    await(people.member(LEGAL, BRUNO));
    await(people.member(LEGAL, CARLA));

    verify(access, times(1)).member("Bearer token-ana", "w-legal", "p-bruno");
    verify(access, times(1)).member("Bearer token-ana", "w-legal", "p-carla");
  }

  @Test
  void answersNoMemberWhenTheAccessDoesNotFindThePerson() {
    answer(Uni.createFrom().failure(new WebApplicationException(404)));

    assertNull(await(people.member(LEGAL, BRUNO)));
  }

  @Test
  void turnsAnyOtherFailureIntoAnInternalFailure() {
    WebApplicationException unauthorized = new WebApplicationException(401);
    answer(Uni.createFrom().failure(unauthorized));
    Uni<WorkspaceMember> lookup = people.member(LEGAL, BRUNO);

    IllegalStateException failure = assertThrows(IllegalStateException.class,
        () -> await(lookup));

    assertSame(unauthorized, failure.getCause());
  }

  @Test
  void turnsAFailureWithoutResponseIntoAnInternalFailure() {
    IllegalArgumentException broken = new IllegalArgumentException("rede");
    answer(Uni.createFrom().failure(broken));
    Uni<WorkspaceMember> lookup = people.member(LEGAL, BRUNO);

    IllegalStateException failure = assertThrows(IllegalStateException.class,
        () -> await(lookup));

    assertSame(broken, failure.getCause());
  }
}
