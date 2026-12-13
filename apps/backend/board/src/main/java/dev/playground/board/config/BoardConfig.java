package dev.playground.board.config;

import io.smallrye.config.ConfigMapping;
import java.time.Duration;

@ConfigMapping(prefix = "board")
public interface BoardConfig {

  String tableName();

  String attachmentsBucket();

  /** O prazo da espera por vaga na coluna do marco (ADR 0042). */
  Duration capacityWaitTimeout();
}
