package dev.processplatform.task.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertFalse;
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

import dev.processplatform.task.core.domain.model.GroupId;
import dev.processplatform.task.core.domain.model.GroupKind;
import dev.processplatform.task.core.domain.model.GroupRef;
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
  void answersTheMemberWithTheRolesAndTheGroupsTheAccessKnows() {
    answer(Uni.createFrom().item(new AccessClient.Member("p-bruno",
        List.of("role-buyers", "role-lawyers"),
        List.of(new AccessClient.MemberGroup("group", "g-1"),
            new AccessClient.MemberGroup("position", "pos-1"),
            new AccessClient.MemberGroup("unit", "u-1")))));

    WorkspaceMember found = await(people.member(LEGAL, BRUNO));

    assertEquals(new WorkspaceMember(LEGAL, BRUNO,
        Set.of(new RoleId("role-buyers"), new RoleId("role-lawyers")),
        Set.of(new GroupRef(GroupKind.GROUP, new GroupId("g-1")),
            new GroupRef(GroupKind.POSITION, new GroupId("pos-1")),
            new GroupRef(GroupKind.UNIT, new GroupId("u-1")))),
        found);
  }

  @Test
  void readsAMemberWithoutRolesNorGroupsAsAMemberWithNone() {
    answer(Uni.createFrom()
        .item(new AccessClient.Member("p-bruno", null, null)));

    WorkspaceMember found = await(people.member(LEGAL, BRUNO));

    assertEquals(Set.of(), found.roles());
    assertEquals(Set.of(), found.groups());
  }

  @Test
  void leavesOutTheKindOfGroupTheTaskDoesNotKnow() {
    answer(Uni.createFrom().item(new AccessClient.Member("p-bruno",
        List.of(), List.of(new AccessClient.MemberGroup("project", "x-1"),
            new AccessClient.MemberGroup("unit", "u-1")))));

    assertEquals(Set.of(new GroupRef(GroupKind.UNIT, new GroupId("u-1"))),
        await(people.member(LEGAL, BRUNO)).groups());
  }

  @Test
  void asksWithTheBearerOfThePersonWhoCalledOncePerPerson() {
    answer(Uni.createFrom().item(new AccessClient.Member("p-bruno",
        List.of(), List.of())));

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
  void turnsAnyOtherFailureAsTheCause() {
    WebApplicationException unauthorized = new WebApplicationException(401);
    answer(Uni.createFrom().failure(unauthorized));
    Uni<WorkspaceMember> lookup = people.member(LEGAL, BRUNO);

    Throwable failure = assertThrows(
        Throwable.class,
        () -> await(lookup));

    assertNotInternal(failure);
    assertSame(unauthorized, failure.getCause());
  }

  @Test
  void keepsAFailureWithoutResponseAsTheCause() {
    IllegalArgumentException broken = new IllegalArgumentException("rede");
    answer(Uni.createFrom().failure(broken));
    Uni<WorkspaceMember> lookup = people.member(LEGAL, BRUNO);

    Throwable failure = assertThrows(
        Throwable.class,
        () -> await(lookup));

    assertNotInternal(failure);
    assertSame(broken, failure.getCause());
  }

  @Test
  void asksAgainWhenTheAccessDoesNotAnswer() {
    when(access.member(anyString(), anyString(), anyString()))
        .thenReturn(Uni.createFrom().failure(new WebApplicationException(504)))
        .thenReturn(Uni.createFrom().item(
            new AccessClient.Member("p-bruno", null, null)));

    assertEquals(BRUNO, await(people.member(LEGAL, BRUNO)).person());
    verify(access, times(2)).member("Bearer token-ana", "w-legal", "p-bruno");
  }

  private static void assertNotInternal(Throwable failure) {
    assertFalse(failure instanceof IllegalStateException,
        "the failure of the access is not an internal one: " + failure);
  }
}
