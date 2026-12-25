package dev.processplatform.run.worker.adapters.out.engine;

import io.smallrye.config.ConfigMapping;
import java.time.Duration;

/**
 * A agenda do vencimento das mensagens guardadas (ADR 0057): ligada ou não, e
 * de quanto em quanto tempo ela dispara uma rodada.
 */
@ConfigMapping(prefix = "run-worker.message-expiry")
public interface MessageExpirySettings {

  boolean enabled();

  Duration every();
}
