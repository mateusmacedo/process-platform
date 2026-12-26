package dev.processplatform.run.worker.adapters.in.engine;

import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.Map;

/**
 * A atividade {@code http.operation.v1}, que chama a operação de um contrato
 * importado, como o worker Go a registra na fila {@code activity-standard}.
 */
@ActivityInterface
public interface HttpOperationActivity {

  @ActivityMethod(name = "http.operation.v1")
  Map<String, Object> call(Map<String, Object> call);
}
