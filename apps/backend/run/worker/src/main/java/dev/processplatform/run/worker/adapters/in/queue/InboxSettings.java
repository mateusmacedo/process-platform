package dev.processplatform.run.worker.adapters.in.queue;

import java.time.Duration;
import java.util.Optional;

import io.smallrye.config.ConfigMapping;

/**
 * Como o worker lê a fila de entrada do {@code run} (ADR 0040). Com a leitura
 * ligada, a URL é obrigatória, e a visibilidade da fila precisa passar do
 * prazo por mensagem: a partida confere os dois.
 */
@ConfigMapping(prefix = "run-worker.inbox")
public interface InboxSettings {

  boolean enabled();

  Optional<String> queueUrl();

  Duration waitTime();

  int maxMessages();

  Duration messageDeadline();

  Duration drainTimeout();
}
