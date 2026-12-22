package dev.processplatform.process.core.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import dev.processplatform.process.core.ProcessError;

/**
 * Uma conexão do workspace (ADR 0044): o destino que as atividades
 * automáticas chamam, com a capacidade e, no HTTP, os cabeçalhos de
 * idempotência e de autenticação. O segredo mora no cofre de segredos; a
 * conexão só diz se ele está configurado.
 *
 * <p>
 * NOTE: o segredo e o cabeçalho de autenticação andam juntos: um não existe
 * sem o outro. {@code revision} é a revisão gravada, que a gravação seguinte
 * confere; a conexão nova nasce na 1.
 *
 * <p>
 * WHY: a troca de servidor (esquema, nome ou porta) de uma conexão com segredo
 * exige o segredo de novo, ou tirá-lo: sem isso, quem altera a conexão
 * mandaria o segredo guardado a um servidor dele, sem nunca o ter lido.
 */
public record Connection(ConnectionId id, WorkspaceId workspace,
    ConnectionSettings settings, boolean secretConfigured, Instant createdAt,
    Instant updatedAt, long revision) {

  public Connection {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(settings, "settings");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(updatedAt, "updatedAt");
    if (revision < 1) {
      throw new IllegalArgumentException(
          "a revisão da conexão começa em 1: " + revision);
    }
    requireSecretWithHeader(settings, secretConfigured);
  }

  public static Connection create(ConnectionId id, WorkspaceId workspace,
      ConnectionSettings settings, boolean withSecret, Instant now) {
    return new Connection(id, workspace, settings, withSecret, now, now, 1);
  }

  /**
   * A conexão com as mudanças, na revisão seguinte; a mesma conexão quando
   * nada muda. O tipo não muda.
   */
  public Connection change(ConnectionChanges changes, Instant now) {
    ConnectionSettings changed = new ConnectionSettings(
        keepOrReplace(changes.name(), settings.name()), settings.type(),
        keepOrReplace(changes.destination(), settings.destination()),
        keepOrReplace(changes.capacity(), settings.capacity()),
        keepOrClear(changes.idempotencyHeader(),
            settings.idempotencyHeader()),
        keepOrClear(changes.authHeader(), settings.authHeader()),
        keepOrReplace(changes.ratePerMinute(), settings.ratePerMinute()),
        domainsAfter(changes.allowedRecipientDomains()));
    requireSecretForNewOrigin(changed, changes);
    boolean withSecret = secretAfter(changes);
    boolean secretReplaced = changes.secret() != null;
    if (changed.equals(settings) && withSecret == secretConfigured
        && !secretReplaced) {
      return this;
    }
    return new Connection(id, workspace, changed, withSecret, createdAt, now,
        revision + 1);
  }

  /**
   * Recusa com {@code precondition_failed} a mudança feita sobre uma revisão
   * que já não é a gravada.
   */
  public void requireRevision(long expected) {
    if (revision != expected) {
      throw ProcessError.preconditionFailed("A conexão mudou desde a última "
          + "leitura. Recarregue e tente de novo.");
    }
  }

  public String name() {
    return settings.name();
  }

  public ConnectionType type() {
    return settings.type();
  }

  public String nameKey() {
    return settings.nameKey();
  }

  private void requireSecretForNewOrigin(ConnectionSettings changed,
      ConnectionChanges changes) {
    boolean keepsTheSecret = secretConfigured && changes.secret() == null
        && !changes.removeSecret();
    if (keepsTheSecret && !changed.sameOrigin(settings)) {
      throw ConnectionSecret.refused("Ao trocar o servidor do destino, "
          + "informe o segredo de novo ou tire-o.");
    }
  }

  private RecipientDomains domainsAfter(List<String> domains) {
    if (domains == null) {
      return settings.allowedRecipientDomains();
    }
    return RecipientDomains.of(domains);
  }

  private boolean secretAfter(ConnectionChanges changes) {
    if (changes.removeSecret()) {
      return false;
    }
    return secretConfigured || changes.secret() != null;
  }

  private static <T> T keepOrReplace(T change, T current) {
    if (change == null) {
      return current;
    }
    return change;
  }

  private static String keepOrClear(String change, String current) {
    if (change == null) {
      return current;
    }
    if (change.isBlank()) {
      return null;
    }
    return change;
  }

  private static void requireSecretWithHeader(ConnectionSettings settings,
      boolean secretConfigured) {
    if (secretConfigured && settings.type() != ConnectionType.HTTP) {
      throw ProcessError.invalidInput(
          "O segredo só vale para conexões HTTP.");
    }
    if (secretConfigured && settings.authHeader() == null) {
      throw ProcessError.invalidInput(
          "Informe o cabeçalho de autenticação que leva o segredo.");
    }
    if (!secretConfigured && settings.authHeader() != null) {
      throw ProcessError.invalidInput(
          "Informe o segredo do cabeçalho de autenticação.");
    }
  }
}
