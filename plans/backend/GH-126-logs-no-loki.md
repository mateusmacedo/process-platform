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

- [x] A busca por `requestId` acha as linhas do BFF, das APIs e dos consumidores.
- [x] O `traceId` da linha abre o trace, e o trace leva às linhas.
- [x] A perda por evento atrasado está medida e escrita no guia.
- [x] O token falso não chega ao Loki.

## Prova no Floci (23/12/2026)

| Conferência                                   | Resultado                                                                                            |
| --------------------------------------------- | ---------------------------------------------------------------------------------------------------- |
| `apply` do `platform`                         | 6 recursos novos, nenhum alterado nem removido                                                       |
| Serviços lidos                                | só os dos prefixos da lista; a própria pilha e o painel em desenvolvimento ficam de fora, sem laço   |
| Rótulos                                       | só `service_name` e `level`                                                                          |
| Passado lido na partida do Collector          | antes da janela de 48 h, quatro lotes (1463 linhas) recusados pelo Loki; depois dela, nenhum         |
| `smoke`                                       | saída 0; a linha chega em 9 s a 16 s; nenhuma marca falsa                                            |
| `requestId` de uma criação de cartão pelo BFF | linhas do `backoffice-bff`, do `access`, do `board`, do `board-consumer` e do `integration-consumer` |
| Navegação, na interface do Grafana            | da linha ao trace pelo campo `traceId`, e do span às linhas por "Related logs"                       |
| Memória                                       | Collector 76 MiB e Loki 96 MiB, de 256 MiB cada um                                                   |

A navegação foi conferida com o trace e a linha do smoke. Com os serviços reais ela depende do `traceId` no log, que chega com a #122.
