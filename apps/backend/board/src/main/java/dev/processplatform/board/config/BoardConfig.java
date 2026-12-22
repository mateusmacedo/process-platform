package dev.processplatform.board.config;

import java.time.Duration;

import io.smallrye.config.ConfigMapping;

@ConfigMapping(prefix = "board")
public interface BoardConfig {

  String tableName();

  String attachmentsBucket();

  /** O prazo da espera por vaga na coluna do marco (ADR 0042). */
  Duration capacityWaitTimeout();
}
