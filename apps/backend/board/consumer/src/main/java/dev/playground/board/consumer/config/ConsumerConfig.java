package dev.playground.board.consumer.config;

import io.smallrye.config.ConfigMapping;

/** A configuração do consumidor, lida do ambiente na partida. */
@ConfigMapping(prefix = "board")
public interface ConsumerConfig {

  String tableName();
}
