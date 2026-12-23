# GH-141: o Loki local e o disco da máquina

Issue [#141](https://github.com/mateusmacedo/process-platform/issues/141), milestone `Observabilidade`. Decisões: [relatório da #141](./GH-141-relatorio-de-decisoes.md).

## Objetivo

O Loki local continua a receber logs enquanto a máquina tiver espaço em disco para o usuário.

## Causa

O Loki 3.7.7 para de gravar quando o disco onde está o WAL passa de 90% de uso (`-ingester.wal-disk-full-threshold`). No Floci esse disco é o da máquina inteira. Em 23/12/2026, às 16:05, ele chegou a 90,02%, e o Collector passou a receber 503 e a descartar linhas.

## Passos

1. `disk_full_threshold: 0.95` no `loki.yaml` do módulo, com teste.
2. Seção "Quando os logs param" no guia de observabilidade local.
3. Resultado da conferência das issues #124, #125 e #134 nos relatórios delas.

## Validação

- `terraform test` do módulo e `validate-config.sh`, com a configuração lida pela própria imagem.
- `infra-local-observability:smoke` com o disco acima de 90%.
