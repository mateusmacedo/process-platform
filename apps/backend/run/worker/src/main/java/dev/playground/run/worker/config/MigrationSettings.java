package dev.playground.run.worker.config;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import java.time.Duration;

/**
 * Os prazos da migração: quanto a execução pode levar para pausar antes de a
 * migração desistir, e quanto um registro precisa ficar parado para o
 * reconciliador tocar nele.
 */
@ConfigMapping(prefix = "run-worker.migration")
public interface MigrationSettings {

  @WithDefault("PT5M")
  Duration pauseTimeout();

  @WithDefault("PT10S")
  Duration quietPeriod();

  @WithDefault("PT30S")
  Duration swapResendAfter();

  @WithDefault("PT15S")
  Duration reconcileEvery();
}
