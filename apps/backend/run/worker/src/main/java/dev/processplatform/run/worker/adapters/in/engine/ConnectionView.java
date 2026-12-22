package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * A conexão como ela vai na entrada da atividade do worker Go (ADR 0044), no
 * contrato dele: o id, o tipo, o destino, a capacidade, os cabeçalhos de
 * idempotência e de autenticação, se o segredo existe, o limite de chamadas
 * por minuto e os domínios de destinatário permitidos. O valor do segredo
 * nunca entra aqui, nem no histórico.
 *
 * <p>
 * NOTE: os cabeçalhos, o limite e os domínios faltam ({@code null}, ou lista
 * vazia nos domínios) quando a conexão não os configura e saem do JSON, como
 * o {@code omitempty} do worker Go, que aplica o padrão dele.
 */
public record ConnectionView(String id, String type, String destination,
    int capacity,
    @JsonInclude(JsonInclude.Include.NON_NULL) String idempotencyHeader,
    @JsonInclude(JsonInclude.Include.NON_NULL) String authHeader,
    boolean secretConfigured,
    @JsonInclude(JsonInclude.Include.NON_NULL) Integer ratePerMinute,
    @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> allowedRecipientDomains) {
}
