package dev.processplatform.run.worker.adapters.in.engine;

/**
 * O pedido de encerrar o agendamento de um Início por tempo: a versão do vínculo
 * que o pediu e o motivo ({@code TimerEnd}).
 */
public record TimerStartClosing(int bindingVersion, String reason) {
}
