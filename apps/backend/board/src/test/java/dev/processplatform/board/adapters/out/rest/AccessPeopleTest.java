package dev.processplatform.board.adapters.out.rest;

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

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WorkspaceMember;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;

class AccessPeopleTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final PersonId BRUNO = new PersonId("p-bruno");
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
  void answersTheMemberWithTheNameTheAccessKnows() {
    answer(Uni.createFrom()
        .item(new AccessClient.Member("p-bruno", "Bruno Lima")));

    WorkspaceMember found = await(people.member(LEGAL, BRUNO));

    assertEquals(new WorkspaceMember(LEGAL, BRUNO, "Bruno Lima"), found);
  }

  @Test
  void asksWithTheBearerOfThePersonWhoCalled() {
    answer(Uni.createFrom().item(new AccessClient.Member("p-bruno", "")));

    await(people.member(LEGAL, BRUNO));

    verify(access).member("Bearer token-ana", "w-legal", "p-bruno");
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
        .thenReturn(
            Uni.createFrom().item(new AccessClient.Member("p-bruno", "")));

    assertEquals(BRUNO, await(people.member(LEGAL, BRUNO)).person());
    verify(access, times(2)).member("Bearer token-ana", "w-legal", "p-bruno");
  }

  private static void assertNotInternal(Throwable failure) {
    assertFalse(failure instanceof IllegalStateException,
        "the failure of the access is not an internal one: " + failure);
  }
}
