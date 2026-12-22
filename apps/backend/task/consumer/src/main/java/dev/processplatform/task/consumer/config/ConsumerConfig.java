package dev.processplatform.task.consumer.config;

import io.smallrye.config.ConfigMapping;

/**
 * A configuração do consumidor, lida do ambiente na partida: a tabela do
 * {@code task} e o ARN do barramento de domínio.
 */
@ConfigMapping(prefix = "task")
public interface ConsumerConfig {

  String tableName();

  String domainBusArn();
}
