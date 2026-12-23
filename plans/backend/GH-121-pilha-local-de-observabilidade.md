# GH-121: pilha local de observabilidade

Decisões: [ADR 0051](../../docs/adr/0051-pilha-local-de-observabilidade.md) e [relatório de decisões](./GH-121-relatorio-de-decisoes.md).

## Objetivo

Ter onde guardar e ver traces no Floci, antes da instrumentação dos serviços: Collector, Tempo e Grafana no env `infra-local-observability`, fora do provisionamento padrão.

## Passos

1. Security group e repositórios ECR no env `platform`.
2. Módulo `observability-stack`, env `observability`, scripts e testes.
3. ADR 0051 e guia de uso.
4. Aplicar no Floci e conferir: `apply`, `smoke`, segundo `plan` sem diferença e `destroy` sem container restante.

## Validação

- Sem o Floci: `fmt`, `validate`, `lint`, `test` e `validate-config` do `infra-local-observability`.
- No Floci, o que só o `apply` prova: os três serviços estáveis, o volume da configuração do Tempo com a imagem do Grafana, o `/grafana` pelo ALB, o smoke e o segundo `plan`.

## Prova no Floci (23/12/2026)

| O que                          | Resultado                                                                                              |
| ------------------------------ | ------------------------------------------------------------------------------------------------------ |
| `plan` e `apply` do `platform` | 22 recursos novos, nenhum alterado ou removido                                                         |
| `apply` da pilha               | três serviços no ar; o Grafana leva cerca de um minuto para partir, e até lá o ALB devolve 502         |
| `smoke`                        | o trace aceito pelo Collector, lido no Tempo e pelo Grafana, sem marca falsa; anônimo recusado com 401 |
| Segundo `plan` dos dois envs   | sem diferença                                                                                          |
| `destroy`                      | 26 recursos removidos, nenhum container restante                                                       |
| Memória em uso                 | Grafana 224 MiB, Tempo 55 MiB, Collector 41 MiB                                                        |

O primeiro `apply` falhou no tamanho da tarefa do Collector, corrigido com teste (relatório de decisões).

## Como voltar atrás

`destroy` do `infra-local-observability` e reversão do PR. O security group e os repositórios saem no `apply` seguinte do `platform`.
