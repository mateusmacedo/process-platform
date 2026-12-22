package dev.processplatform.process.core.domain.model;

import java.util.Objects;

import dev.processplatform.process.core.ProcessError;

/**
 * Até onde as conexões HTTP podem apontar (ADR 0044): o destino usa só as
 * portas 80 e 443, e o segredo só viaja cifrado, para {@code https://}. O
 * caso de uso a confere na conexão criada ou alterada, antes de gravar.
 *
 * <p>
 * WHY: os destinos do ambiente local (o Floci, o servidor simulado das
 * jornadas) respondem em {@code http://} e em porta alta;
 * {@code localDestinations} os libera, e só a configuração do ambiente local e
 * a dos testes o ligam. Na AWS, uma porta qualquer abriria o worker para
 * ataques entre protocolos contra serviços de terceiros, e o segredo em
 * {@code http://} passaria em texto claro pela rede.
 */
public record DestinationPolicy(boolean localDestinations) {

  public static final DestinationPolicy STRICT = new DestinationPolicy(false);
  public static final DestinationPolicy LOCAL = new DestinationPolicy(true);

  /** Recusa com {@code invalid_destination} a conexão fora da política. */
  public void require(Connection connection) {
    Objects.requireNonNull(connection, "connection");
    if (localDestinations || connection.type() != ConnectionType.HTTP) {
      return;
    }
    HttpOrigin origin = HttpOrigin.of(connection.settings().destination());
    if (!origin.webPort()) {
      throw ProcessError.invalidDestination(
          "O destino da conexão HTTP usa a porta 80 ou a 443.");
    }
    if (connection.secretConfigured() && !origin.secure()) {
      throw ProcessError.invalidDestination("A conexão com segredo só aceita "
          + "destino https://, para o segredo viajar cifrado.");
    }
  }
}
