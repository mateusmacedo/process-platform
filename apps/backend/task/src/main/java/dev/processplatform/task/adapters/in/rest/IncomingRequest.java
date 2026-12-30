package dev.processplatform.task.adapters.in.rest;

import java.util.Map;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import jakarta.enterprise.context.RequestScoped;

/**
 * O pedido em curso, como chegou: o método, o caminho e o corpo, para o hash
 * que acompanha a chave de idempotência, e o {@code requestId}, que vira a
 * correlação dos fatos.
 */
@RequestScoped
public class IncomingRequest {

  private static final byte SEPARATOR = '\n';

  private String method = "";
  private String path = "";
  private String requestId = "";
  private Map<String, String> route = Map.of();
  private byte[] body = new byte[0];

  public void start(String method, String path, String requestId) {
    this.method = method;
    this.path = path;
    this.requestId = requestId;
  }

  public void body(byte[] received) {
    this.body = received.clone();
  }

  public void route(Map<String, String> routeFields) {
    this.route = routeFields;
  }

  Map<String, String> route() {
    return route;
  }

  public String requestId() {
    return requestId;
  }

  /** O SHA-256 do método, do caminho e do corpo, em hexadecimal. */
  public String hash() {
    MessageDigest digest = sha256();
    digest.update(method.getBytes(StandardCharsets.UTF_8));
    digest.update(SEPARATOR);
    digest.update(path.getBytes(StandardCharsets.UTF_8));
    digest.update(SEPARATOR);
    digest.update(body);
    return HexFormat.of().formatHex(digest.digest());
  }

  /** WHY: toda JVM é obrigada a oferecer o SHA-256. */
  private static MessageDigest sha256() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException missing) {
      throw new IllegalStateException(missing);
    }
  }
}
