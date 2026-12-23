package dev.processplatform.process.adapters.in.rest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca a rota que o client de máquina do {@code activity-worker} pode chamar:
 * só a leitura de uma conexão, que ele faz antes de conferir um campo de
 * formulário (ADR 0054); nas outras, o token dele recusa com 403
 * ({@link MachineCallers}).
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface OpenToActivityWorker {
}
