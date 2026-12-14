package dev.playground.run.worker.adapters.in.engine;

import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.Map;

/**
 * A atividade {@code email.send.v1} como o worker Go a registra na fila
 * {@code activity-standard} (ADR 0044), com a entrada e a saída como JSON
 * genérico, para o teste conferir os nomes dos campos do contrato.
 */
@ActivityInterface
public interface EmailSendActivity {

  @ActivityMethod(name = "email.send.v1")
  Map<String, Object> send(Map<String, Object> call);
}
