# observability-stack

Pilha local de observabilidade ([ADR 0051](../../../../docs/adr/0051-pilha-local-de-observabilidade.md)): Collector, Tempo, Loki e Grafana, um serviço ECS por componente, com nome no Cloud Map. Quem usa é o env [`observability`](../../envs/local/observability); como subir e consultar está no [guia](../../../../docs/guides/observabilidade-local.md).

- `config/`: a configuração do Collector, do Tempo e do Loki, o modelo dos receivers de log e o dashboard do Grafana, os mesmos que vão na task definition.
- `scripts/test-redaction.sh` e `scripts/test-log-redaction.sh`: passam um trace e linhas de log com marcas falsas pelo Collector, num container descartável sem rede.
- `tests/`: `terraform test` com o provider simulado, e o trace e as linhas de log usados pelos testes (o trace, também pelo smoke).
