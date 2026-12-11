package dev.playground.board.consumer.config;

import io.smallrye.config.ConfigMapping;

/**
 * A configuração do consumidor, lida do ambiente na partida: a tabela do
 * {@code board} e o ARN do barramento de domínio.
 */
@ConfigMapping(prefix = "board")
public interface ConsumerConfig {

  String tableName();

  String domainBusArn();
}
