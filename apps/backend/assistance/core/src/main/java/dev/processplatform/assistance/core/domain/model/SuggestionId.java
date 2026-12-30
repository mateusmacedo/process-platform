package dev.processplatform.assistance.core.domain.model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import dev.processplatform.idempotency.IdempotencyKey;

/**
 * O identificador da sugestão, tirado do espaço, da pessoa e da chave do
 * pedido.
 *
 * <p>
 * WHY: a repetição do pedido chega à mesma sugestão pela chave primária, sem
 * recibo à parte, e não custa outra chamada ao modelo (ADR 0065).
 */
public record SuggestionId(String value) {

  private static final byte SEPARATOR = 0x1F;
  private static final int LENGTH = 32;

  public SuggestionId {
    value = Identifier.of(value, "a sugestão");
  }

  /**
   * WHY: o separador de unidade (0x1F) impede que dois pedidos diferentes,
   * cujas partes se encostam, gerem o mesmo texto antes do resumo.
   */
  public static SuggestionId of(WorkspaceId workspace, PersonId person,
      IdempotencyKey key) {
    MessageDigest digest = sha256();
    for (String part : new String[]{workspace.value(), person.value(),
        key.value()}) {
      digest.update(part.getBytes(StandardCharsets.UTF_8));
      digest.update(SEPARATOR);
    }
    String hash = HexFormat.of().formatHex(digest.digest());
    return new SuggestionId(hash.substring(0, LENGTH));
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
