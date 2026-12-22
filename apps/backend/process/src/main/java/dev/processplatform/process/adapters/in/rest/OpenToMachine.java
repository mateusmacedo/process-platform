package dev.processplatform.process.adapters.in.rest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca a rota que o client de máquina do {@code run} pode chamar: só a
 * leitura de versões publicadas (ADR 0033) e a de uma conexão, que o worker
 * lê antes de chamar a atividade (ADR 0044); nas outras, o token de máquina
 * recusa com 403 ({@link MachineCallers}).
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface OpenToMachine {
}
