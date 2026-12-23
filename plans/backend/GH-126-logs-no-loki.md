# GH-126: logs no Loki

Parte do tema Observabilidade, sobre a pilha da #121. Decisão: [ADR 0051](../../docs/adr/0051-pilha-local-de-observabilidade.md); uso: [guia](../../docs/guides/observabilidade-local.md); escolhas: [relatório de decisões](./GH-126-relatorio-de-decisoes.md).

## Escopo

- Loki no env `infra-local-observability`, com retenção de 24 h.
- O Collector lê os grupos de log dos serviços e envia ao Loki, sem mudar o contrato de log.
- Rótulos: só serviço e nível.
- Limpeza de credencial no corpo antes do Loki, com teste.
- Navegação entre log e trace e dashboard com as buscas prontas.
- Medição da perda por evento atrasado.

Fora: envio direto por OTLP, retenção longa, AWS real e métricas.

## Ordem de aplicação

1. `infra-local-platform` (repositório `loki` no ECR e regra da porta 3100).
2. `infra-local-observability` (`validate-config`, `apply`, `smoke`).
3. `scripts/measure-late-events.sh`, e o resultado vai para o guia.

## Critérios de aceite

- [ ] A busca por `requestId` acha as linhas do BFF, das APIs e dos consumidores.
- [ ] O `traceId` da linha abre o trace, e o trace leva às linhas.
- [ ] A perda por evento atrasado está medida e escrita no guia.
- [ ] O token falso não chega ao Loki.
