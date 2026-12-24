# observability-stack

Pilha local de observabilidade ([ADR 0051](../../../../docs/adr/0051-pilha-local-de-observabilidade.md)): Collector, Tempo, Loki, Prometheus e Grafana, um serviço ECS por componente, com nome no Cloud Map. Quem usa é o env [`observability`](../../envs/local/observability); como subir e consultar está no [guia](../../../../docs/guides/observabilidade-local.md).

- `config/`: a configuração do Collector, do Tempo, do Loki e do Prometheus, o modelo dos receivers de log e os dashboards do Grafana, os mesmos que vão na task definition. O **Execução** (`grafana-dashboard-runs.json`) é o único de medida de negócio: lê do Loki as linhas EMF do `run-worker`, porque no Floci elas ficam só no log.
- `scripts/test-redaction.sh` e `scripts/test-log-redaction.sh`: passam um trace e linhas de log com marcas falsas pelo Collector, num container descartável sem rede.
- `scripts/test-span-metrics.sh`: leva um trace com ids pelo Collector até um Prometheus, sem rede, e confere nomes, rótulos, contagem e exemplo.
- `tests/`: `terraform test` com o provider simulado, e o trace e as linhas de log usados pelos testes (o trace, também pelo smoke).
