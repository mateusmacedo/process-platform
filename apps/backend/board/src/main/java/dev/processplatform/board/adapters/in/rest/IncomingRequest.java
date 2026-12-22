package dev.processplatform.board.adapters.in.rest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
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
  private byte[] body = new byte[0];
  private long startedAt = System.nanoTime();

  public void start(String method, String path, String requestId) {
    this.method = method;
    this.path = path;
    this.requestId = requestId;
    this.startedAt = System.nanoTime();
  }

  /** O tempo desde o começo do pedido, pelo relógio monotônico da JVM. */
  public Duration elapsed() {
    return Duration.ofNanos(System.nanoTime() - startedAt);
  }

  public void body(byte[] received) {
    this.body = received.clone();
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
