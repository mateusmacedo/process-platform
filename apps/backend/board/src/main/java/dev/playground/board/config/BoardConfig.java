package dev.playground.board.config;

import io.smallrye.config.ConfigMapping;

@ConfigMapping(prefix = "board")
public interface BoardConfig {

  String tableName();

  String attachmentsBucket();
}
