package dev.processplatform.board.core.application.service;

/**
 * Os casos de uso que o recurso chama com o corpo da requisição: criar, editar,
 * remover e testar uma automação.
 */
public record AutomationWriteCases(CreateAutomation createAutomation,
    EditAutomation editAutomation, RemoveAutomation removeAutomation,
    TestAutomation testAutomation) {
}
