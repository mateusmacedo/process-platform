package dev.processplatform.board.core.application.service;

/** Os casos de uso de leitura das automações que o recurso expõe. */
public record AutomationQueries(ListAutomations listAutomations,
    FindAutomation findAutomation,
    ListAutomationExecutions listAutomationExecutions) {
}
