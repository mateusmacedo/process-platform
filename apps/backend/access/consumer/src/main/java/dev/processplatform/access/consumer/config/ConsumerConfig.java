package dev.processplatform.access.consumer.config;

import io.smallrye.config.ConfigMapping;

/**
 * A configuração do consumidor, lida do ambiente na partida: a tabela do
 * {@code access} e o ARN do barramento de domínio.
 */
@ConfigMapping(prefix = "access")
public interface ConsumerConfig {

  String tableName();

  String domainBusArn();
}
