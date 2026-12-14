package dev.playground.run.worker.adapters.in.engine;

import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.Map;

/**
 * A atividade {@code http.request.v1} como o worker Go a registra na fila
 * {@code activity-standard} (ADR 0044), com a entrada e a saída como JSON
 * genérico, para o teste conferir os nomes dos campos do contrato.
 */
@ActivityInterface
public interface HttpRequestActivity {

  @ActivityMethod(name = "http.request.v1")
  Map<String, Object> request(Map<String, Object> call);
}
