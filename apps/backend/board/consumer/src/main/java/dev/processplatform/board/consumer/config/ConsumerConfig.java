package dev.processplatform.board.consumer.config;

import java.time.Duration;

import io.smallrye.config.ConfigMapping;

/**
 * A configuração do consumidor, lida do ambiente na partida: a tabela do
 * {@code board}, o ARN do barramento de domínio e o prazo da espera por vaga
 * (ADR 0042).
 */
@ConfigMapping(prefix = "board")
public interface ConsumerConfig {

  String tableName();

  String domainBusArn();

  Duration capacityWaitTimeout();
}
