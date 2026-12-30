package dev.processplatform.process.core.application.service;

/** Os casos de uso de leitura dos processos que o recurso expõe. */
public record ProcessQueries(ListProcesses listProcesses,
    ViewProcess viewProcess) {
}
