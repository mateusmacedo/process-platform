package dev.processplatform.process.core.application.service;

/** Os casos de uso que o recurso chama para mudar os processos. */
public record ProcessWriteCases(CreateProcess createProcess,
    EditProcess editProcess, ArchiveProcess archiveProcess,
    RestoreProcess restoreProcess, DuplicateProcess duplicateProcess) {
}
