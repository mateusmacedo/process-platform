# GH-127: latência e erro por rota no Prometheus

Parte do tema Observabilidade, sobre a pilha da #121 e da #126. Decisão: [ADR 0051](../../docs/adr/0051-pilha-local-de-observabilidade.md); uso: [guia](../../docs/guides/observabilidade-local.md); escolhas: [relatório de decisões](./GH-127-relatorio-de-decisoes.md).

## Escopo

- Prometheus no env `infra-local-observability`, com retenção de 24 h e sem endereço público.
- Conector `span_metrics` no Collector: latência, volume e erro dos spans de servidor.
- Rótulos: serviço, rota como modelo, método e classe de status, com teste automatizado.
- Exemplos ligando o ponto do gráfico ao trace.
- Painéis "Serviços", "Serviço" e "Pilha", provisionados.

Fora: substituir o EMF, alarmes, metas de serviço e AWS real.

## Ordem de aplicação

1. `infra-local-platform` (repositório `prometheus` no ECR e regra da porta 9090).
2. `infra-local-observability` (`validate-config`, `apply`, `smoke`).
3. Jornada no Floci e conferência dos painéis contra o log.

## Critérios de aceite

Provados no Floci em 23/12/2026; os percentis das tabelas foram corrigidos depois e pedem a reaplicação. Detalhe no relatório de decisões.

- [x] Depois da jornada, os painéis mostram as rotas usadas, com latência e erro que batem com o log.
- [x] Um erro provocado aparece no painel e leva ao trace dele.
- [x] Nenhum id em rótulo de métrica, com checagem automatizada.
- [x] Os painéis nascem do repositório, sem passo manual.
