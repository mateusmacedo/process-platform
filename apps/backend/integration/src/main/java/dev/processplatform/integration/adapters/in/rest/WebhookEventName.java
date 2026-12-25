package dev.processplatform.integration.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * O nome de um evento de webhook no contrato: o tipo com a versão, como o
 * serviço o reconhece. Só descreve o esquema dos itens de {@code events}; os
 * valores trafegam como texto.
 *
 * <p>
 * WHY: sem os nomes no contrato, o painel passou a mandar o tipo sem a versão
 * e nenhuma conferência acusou. {@code WebhookEventNameTest} mantém esta lista
 * igual à do domínio.
 */
@Schema(name = "WebhookEventName", type = SchemaType.STRING, enumeration = {
    "card.created.v1", "card.moved.v1", "task.decided.v1", "run.closed.v1",
    "message.sent.v1"})
interface WebhookEventName {
}
