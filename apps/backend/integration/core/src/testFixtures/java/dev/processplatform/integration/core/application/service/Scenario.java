package dev.processplatform.integration.core.application.service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WebhookDefinition;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSecret;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import dev.processplatform.integration.core.domain.model.WorkspaceGrants;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** O cenário comum dos testes dos casos de uso: relógio, pessoa e portas. */
public final class Scenario {

  public static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  public static final PersonId ACTOR = new PersonId("p-1");
  public static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");
  public static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  public static final IdempotencyKey KEY = new IdempotencyKey("key-1");
  public static final String HTTPS_URL = "https://hooks.example.com/in";

  public final InMemoryWebhooks store = new InMemoryWebhooks();
  private final Set<IntegrationPermission> permissions;
  private int nextId = 1;

  public Scenario() {
    this(EnumSet.of(IntegrationPermission.MANAGE_WORKSPACE));
  }

  public Scenario(Set<IntegrationPermission> permissions) {
    this.permissions = EnumSet.noneOf(IntegrationPermission.class);
    this.permissions.addAll(permissions);
  }

  public Grants grants() {
    return new Grants() {
      @Override
      public Uni<WorkspaceGrants> in(WorkspaceId workspace) {
        return Uni.createFrom().item(
            new WorkspaceGrants(workspace, ACTOR, permissions));
      }
    };
  }

  public Supplier<WebhookId> ids() {
    return () -> new WebhookId("sub-" + nextId++);
  }

  public Supplier<WebhookSecret> secrets() {
    SecureRandom random = new SecureRandom();
    return () -> WebhookSecret.generate(random);
  }

  public static WebhookDefinition definition() {
    return WebhookDefinition.of("Financeiro", HTTPS_URL,
        List.of("card.created.v1", "run.closed.v1"), true, false);
  }

  public static WebhookSubscription subscription(WebhookId id, long revision) {
    return new WebhookSubscription(id, WORKSPACE, definition(),
        "process-platform/test/w-1/" + id.value(), revision, false, ACTOR,
        ACTOR,
        NOW, NOW);
  }

  public static WebhookSecret anySecret() {
    return WebhookSecret.generate(new SecureRandom());
  }
}
