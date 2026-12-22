package dev.processplatform.run.worker.config;

import java.time.Duration;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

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
