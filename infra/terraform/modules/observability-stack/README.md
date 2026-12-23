# observability-stack

Pilha local de observabilidade ([ADR 0051](../../../../docs/adr/0051-pilha-local-de-observabilidade.md)): Collector, Tempo e Grafana, um serviço ECS por componente, com nome no Cloud Map. Quem usa é o env [`observability`](../../envs/local/observability); como subir e consultar está no [guia](../../../../docs/guides/observabilidade-local.md).

- `config/`: a configuração do Collector e do Tempo, a mesma que vai na task definition.
- `scripts/test-redaction.sh`: passa um trace com marcas falsas pelo Collector, num container descartável sem rede.
- `tests/`: `terraform test` com o provider simulado, e o trace usado pelo teste e pelo smoke.
