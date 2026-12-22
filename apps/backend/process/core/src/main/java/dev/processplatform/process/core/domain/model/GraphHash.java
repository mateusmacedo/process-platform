package dev.processplatform.process.core.domain.model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.regex.Pattern;

import dev.processplatform.process.graph.domain.model.Graph;

/**
 * O resumo SHA-256 da {@link CanonicalGraph forma canônica} do grafo, em 64
 * dígitos hexadecimais minúsculos: dois grafos com o mesmo processo têm o
 * mesmo resumo, mesmo com o desenho arrumado de outro jeito.
 */
public record GraphHash(String value) {

  private static final Pattern HEX_SHA_256 = Pattern.compile("^[0-9a-f]{64}$");
  private static final String ALGORITHM = "SHA-256";

  public GraphHash {
    Objects.requireNonNull(value, "value");
    if (!HEX_SHA_256.matcher(value).matches()) {
      throw new IllegalArgumentException(
          "o resumo do grafo precisa de 64 dígitos hexadecimais: " + value);
    }
  }

  public static GraphHash of(Graph graph) {
    byte[] text = CanonicalGraph.text(graph).getBytes(StandardCharsets.UTF_8);
    return new GraphHash(HexFormat.of().formatHex(sha256().digest(text)));
  }

  /**
   * WHY: qualquer Java traz o SHA-256 (exigência da especificação da
   * plataforma); a falta dele é defeito do ambiente, não do grafo.
   */
  private static MessageDigest sha256() {
    try {
      return MessageDigest.getInstance(ALGORITHM);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("o Java não tem o " + ALGORITHM, e);
    }
  }
}
