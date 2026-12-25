package dev.processplatform.run.worker.adapters.in.engine;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.IdempotencyKey;

/**
 * O contexto de cada gravação que o workflow pede: a chave é a causa que ele
 * manda, e o resumo do pedido, o do próprio conteúdo, para a atividade que
 * roda de novo depois de gravar encontrar o recibo (ADR 0032).
 */
final class ActivityContexts {

  private static final ObjectMapper JSON = new ObjectMapper();

  private ActivityContexts() {
  }

  static CommandContext of(String key, String correlationId,
      Object payload) {
    return new CommandContext(Actor.system(), new IdempotencyKey(key),
        digest(payload), correlationId);
  }

  private static String digest(Object payload) {
    try {
      byte[] canonical = JSON.writeValueAsString(payload)
          .getBytes(StandardCharsets.UTF_8);
      byte[] hash = MessageDigest.getInstance("SHA-256").digest(canonical);
      return HexFormat.of().formatHex(hash);
    } catch (JsonProcessingException | NoSuchAlgorithmException impossible) {
      throw new IllegalStateException(impossible);
    }
  }
}
