package dev.processplatform.process.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * O que muda na conexão: o campo que falta fica como está; nos cabeçalhos,
 * {@code null} ou o texto vazio os tiram, nos domínios de destinatário,
 * {@code null} ou a lista vazia os tiram, e no segredo, o texto vazio o tira.
 * O tipo não muda e, quando vem, precisa ser o da conexão. Trocar o servidor
 * do destino de uma conexão com segredo exige o segredo de novo, ou tirá-lo.
 *
 * <p>
 * WHY: classe com setters, e não record, porque o Jackson só chama o setter
 * do campo que veio no corpo: o cabeçalho ausente fica nulo (mantém) e o
 * {@code null} explícito vira texto vazio (tira), sem {@code Optional}; os
 * domínios seguem a mesma ideia, com a lista vazia no lugar do texto. O
 * {@code toString} esconde o segredo, que iria a qualquer log que imprimisse
 * o pedido.
 */
public final class ChangeConnectionRequest {

  private static final String CLEARED = "";

  @Schema(nullable = true)
  private String name;

  @Schema(nullable = true)
  private String type;

  @Schema(nullable = true)
  private String destination;

  @Schema(nullable = true)
  private Integer capacity;

  @Schema(nullable = true)
  private String idempotencyHeader;

  @Schema(nullable = true)
  private String authHeader;

  @Schema(nullable = true)
  private Integer ratePerMinute;

  @Schema(nullable = true)
  private List<String> allowedRecipientDomains;

  @Schema(nullable = true, writeOnly = true)
  private String secret;

  public String name() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String type() {
    return type;
  }

  public void setType(String type) {
    this.type = type;
  }

  public String destination() {
    return destination;
  }

  public void setDestination(String destination) {
    this.destination = destination;
  }

  public Integer capacity() {
    return capacity;
  }

  public void setCapacity(Integer capacity) {
    this.capacity = capacity;
  }

  /** Nulo quando o campo não veio; vazio quando veio para tirar. */
  public String idempotencyHeader() {
    return idempotencyHeader;
  }

  public void setIdempotencyHeader(String idempotencyHeader) {
    this.idempotencyHeader = clearedWhenNull(idempotencyHeader);
  }

  /** Nulo quando o campo não veio; vazio quando veio para tirar. */
  public String authHeader() {
    return authHeader;
  }

  public void setAuthHeader(String authHeader) {
    this.authHeader = clearedWhenNull(authHeader);
  }

  public Integer ratePerMinute() {
    return ratePerMinute;
  }

  public void setRatePerMinute(Integer ratePerMinute) {
    this.ratePerMinute = ratePerMinute;
  }

  /** Nula quando o campo não veio; vazia quando veio para tirar. */
  public List<String> allowedRecipientDomains() {
    return allowedRecipientDomains;
  }

  public void setAllowedRecipientDomains(List<String> allowedRecipientDomains) {
    this.allowedRecipientDomains = allowedRecipientDomains == null
        ? List.of()
        : allowedRecipientDomains;
  }

  public String secret() {
    return secret;
  }

  public void setSecret(String secret) {
    this.secret = secret;
  }

  @Override
  public String toString() {
    return "ChangeConnectionRequest[name=" + name + ", type=" + type
        + ", destination=" + destination + ", capacity=" + capacity
        + ", idempotencyHeader=" + idempotencyHeader + ", authHeader="
        + authHeader + ", ratePerMinute=" + ratePerMinute
        + ", allowedRecipientDomains=" + allowedRecipientDomains + ", secret="
        + SecretInput.redacted(secret) + "]";
  }

  private static String clearedWhenNull(String header) {
    if (header == null) {
      return CLEARED;
    }
    return header;
  }
}
