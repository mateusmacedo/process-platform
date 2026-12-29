package dev.processplatform.access.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.awaitility.Awaitility;
import org.eclipse.microprofile.health.HealthCheckResponse.Status;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.access.core.domain.port.out.People;
import dev.processplatform.access.core.domain.port.out.Roles;
import dev.processplatform.access.core.domain.port.out.Workspaces;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.smallrye.mutiny.Uni;

class InstanceWarmUpTest {

  private static final int PATIENCE_MILLIS = 5_000;

  private final People people = mock(People.class);
  private final Memberships memberships = mock(Memberships.class);
  private final Workspaces workspaces = mock(Workspaces.class);
  private final Roles roles = mock(Roles.class);
  private final IdentityAdministration identities = mock(
      IdentityAdministration.class);
  private final InstanceWarmUp warmUp = new InstanceWarmUp(people, memberships,
      workspaces, roles, identities);

  @BeforeEach
  void findNobody() {
    when(people.findByIdentity(any())).thenReturn(Uni.createFrom().nullItem());
    when(memberships.of(any())).thenReturn(Uni.createFrom().item(List.of()));
    when(workspaces.find(any())).thenReturn(Uni.createFrom().nullItem());
    when(roles.in(any())).thenReturn(Uni.createFrom().item(List.of()));
    when(identities.platformMembers())
        .thenReturn(Uni.createFrom().item(List.of()));
  }

  @AfterEach
  void stop() {
    warmUp.stopping(new ShutdownEvent());
  }

  @Test
  void staysOutUntilTheReadsAnswer() {
    when(roles.in(any())).thenReturn(Uni.createFrom().nothing());

    warmUp.started(new StartupEvent());

    verify(roles, timeout(PATIENCE_MILLIS)).in(any());
    assertEquals(Status.DOWN, warmUp.call().getStatus());
  }

  @Test
  void isReadyAfterReadingWithoutWriting() {
    warmUp.started(new StartupEvent());

    awaitReady();
    verify(people).findByIdentity(any());
    verify(memberships).of(any());
    verify(workspaces).find(any());
    verify(roles).in(any());
    verify(identities).platformMembers();
    verifyNoMoreInteractions(people, memberships, workspaces, roles,
        identities);
  }

  @Test
  void triesAgainWhenTheTableDoesNotAnswer() {
    when(people.findByIdentity(any()))
        .thenReturn(Uni.createFrom().failure(new IllegalStateException("fora")))
        .thenReturn(Uni.createFrom().nullItem());

    warmUp.started(new StartupEvent());

    awaitReady();
    verify(people, times(2)).findByIdentity(any());
  }

  @Test
  void doesNotWaitForTheIdentityProvider() {
    when(identities.platformMembers()).thenReturn(Uni.createFrom().failure(
        AccessError.identityUnavailable("O provedor não respondeu.")));

    warmUp.started(new StartupEvent());

    awaitReady();
    verify(people).findByIdentity(any());
  }

  @Test
  void doesNotReachTheIdentityProviderWithoutTheTable() {
    when(memberships.of(any())).thenReturn(
        Uni.createFrom().failure(new IllegalStateException("fora")));

    warmUp.started(new StartupEvent());

    verify(memberships, timeout(PATIENCE_MILLIS).atLeast(2)).of(any());
    verify(identities, never()).platformMembers();
    assertEquals(Status.DOWN, warmUp.call().getStatus());
  }

  private void awaitReady() {
    Awaitility.await().until(() -> warmUp.call().getStatus() == Status.UP);
  }
}
