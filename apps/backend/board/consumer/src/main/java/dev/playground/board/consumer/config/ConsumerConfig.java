package dev.playground.board.consumer.config;

import io.smallrye.config.ConfigMapping;
import java.time.Duration;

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
