package dev.processplatform.access.config;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

import org.eclipse.microprofile.health.HealthCheck;
import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.Readiness;
import org.jboss.logging.Logger;

import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.access.core.domain.port.out.People;
import dev.processplatform.access.core.domain.port.out.Roles;
import dev.processplatform.access.core.domain.port.out.Workspaces;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import io.smallrye.mutiny.subscription.Cancellable;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

/**
 * Prepara a instância antes de ela receber pedidos: faz as leituras da primeira
 * consulta, com chaves que não existem, e só então a prontidão sobe. Nada é
 * gravado.
 *
 * <p>
 * WHY: a primeira leitura monta os clientes e os esquemas da tabela. Feita no
 * primeiro pedido de alguém, ela passava do prazo de 5 s dos serviços que
 * consultam o access.
 *
 * <p>
 * NOTE: sem a tabela, a instância não responde a nenhuma consulta, e por isso
 * tenta de novo e continua fora. O provedor de identidade fora do ar não a
 * segura: quem já tem cadastro entra sem ele.
 */
@Readiness
@ApplicationScoped
public class InstanceWarmUp implements HealthCheck {

  static final Duration FIRST_PAUSE = Duration.ofMillis(500);
  static final Duration LONGEST_PAUSE = Duration.ofSeconds(5);

  private static final Logger LOG = Logger.getLogger(InstanceWarmUp.class);
  private static final String NOBODY = "warm-up";
  private static final PersonId PERSON = new PersonId(NOBODY);
  private static final WorkspaceId WORKSPACE = new WorkspaceId(NOBODY);
  private static final ExternalIdentity IDENTITY = new ExternalIdentity(NOBODY,
      NOBODY);

  private final People people;
  private final Memberships memberships;
  private final Workspaces workspaces;
  private final Roles roles;
  private final IdentityAdministration identities;
  private final AtomicBoolean warm = new AtomicBoolean();
  private final AtomicBoolean failed = new AtomicBoolean();
  private Cancellable warmingUp;

  InstanceWarmUp(People people, Memberships memberships,
      Workspaces workspaces, Roles roles, IdentityAdministration identities) {
    this.people = people;
    this.memberships = memberships;
    this.workspaces = workspaces;
    this.roles = roles;
    this.identities = identities;
  }

  void started(@Observes StartupEvent event) {
    long startedAt = System.nanoTime();
    warmingUp = Uni.createFrom().deferred(this::firstReads)
        .runSubscriptionOn(Infrastructure.getDefaultWorkerPool()).onFailure()
        .invoke(this::logFirstFailure).onFailure().retry()
        .withBackOff(FIRST_PAUSE, LONGEST_PAUSE).indefinitely().subscribe()
        .with(done -> ready(startedAt));
  }

  void stopping(@Observes ShutdownEvent event) {
    if (warmingUp != null) {
      warmingUp.cancel();
    }
  }

  @Override
  public HealthCheckResponse call() {
    return HealthCheckResponse.named("warm-up").status(warm.get()).build();
  }

  private Uni<Void> firstReads() {
    return people.findByIdentity(IDENTITY)
        .chain(() -> memberships.of(PERSON))
        .chain(() -> workspaces.find(WORKSPACE))
        .chain(() -> roles.in(WORKSPACE)).chain(this::firstIdentityRead);
  }

  private Uni<Void> firstIdentityRead() {
    return identities.platformMembers().replaceWithVoid().onFailure()
        .invoke(failure -> LOG.warn(
            "Instance warm-up skipped the identity provider", failure))
        .onFailure().recoverWithNull();
  }

  private void logFirstFailure(Throwable failure) {
    if (failed.compareAndSet(false, true)) {
      LOG.warn("Instance warm-up failed; trying again until it succeeds",
          failure);
    }
  }

  private void ready(long startedAt) {
    warm.set(true);
    LOG.infof("Instance warmed up durationMs=%d",
        Duration.ofNanos(System.nanoTime() - startedAt).toMillis());
  }
}
