package dev.processplatform.run.consumer.config;

import io.smallrye.config.ConfigMapping;

/**
 * A configuração do consumidor, lida do ambiente na partida: a tabela do
 * {@code run} e o ARN do barramento de domínio.
 */
@ConfigMapping(prefix = "run")
public interface ConsumerConfig {

  String tableName();

  String domainBusArn();
}
