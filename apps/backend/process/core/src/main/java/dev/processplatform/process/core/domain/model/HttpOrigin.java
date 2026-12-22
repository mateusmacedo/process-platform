package dev.processplatform.process.core.domain.model;

import java.net.URI;
import java.util.Locale;
import java.util.Objects;

/**
 * A origem de um destino HTTP: esquema, servidor e porta, com a porta padrão
 * do esquema quando o endereço não a diz. Dois destinos com a mesma origem
 * falam com o mesmo servidor, ainda que o caminho mude.
 */
public record HttpOrigin(String scheme, String host, int port) {

  static final int HTTP_PORT = 80;
  static final int HTTPS_PORT = 443;
  private static final String HTTPS = "https";
  private static final int NO_PORT = -1;

  public HttpOrigin {
    Objects.requireNonNull(scheme, "scheme");
    Objects.requireNonNull(host, "host");
  }

  /** A origem de um destino que {@link ConnectionSettings} já conferiu. */
  public static HttpOrigin of(String destination) {
    URI address = URI.create(destination);
    String scheme = address.getScheme().toLowerCase(Locale.ROOT);
    String host = address.getHost().toLowerCase(Locale.ROOT);
    return new HttpOrigin(scheme, host, portOf(scheme, address.getPort()));
  }

  /** O destino cifrado, por {@code https://}. */
  public boolean secure() {
    return HTTPS.equals(scheme);
  }

  /** A porta é a 80 ou a 443, as da web. */
  public boolean webPort() {
    return port == HTTP_PORT || port == HTTPS_PORT;
  }

  private static int portOf(String scheme, int port) {
    if (port != NO_PORT) {
      return port;
    }
    return HTTPS.equals(scheme) ? HTTPS_PORT : HTTP_PORT;
  }
}
