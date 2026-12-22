package dev.processplatform.run.worker.adapters.out.engine;

import io.smallrye.config.ConfigMapping;
import java.time.Duration;

/**
 * A agenda do reconciliador (ADR 0029): ligada ou não, e de quanto em quanto
 * tempo ela dispara uma rodada.
 */
@ConfigMapping(prefix = "run-worker.reconciler")
public interface ReconcilerSettings {

  boolean enabled();

  Duration every();
}
