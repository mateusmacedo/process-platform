# GH-83: relatório de decisões

Relatório da issue [#83](https://github.com/mateusmacedo/process-platform/issues/83), "Tirar o adm-zip, o aws-sdk v2 e o uuid vulneráveis que chegam pelo serverless-localstack", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-83-plugin-serverless-localstack.md](./GH-83-plugin-serverless-localstack.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                               | Escolha                                                                                                                                        |
| ---------------- | ------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir                           | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto                     |
| 21/12/2026 20:40 | Quantos PRs para as issues que restam | Dois PRs no total (pedido do mantenedor: um PR por issue, com o CI completo, não é aceitável). Esta issue vai no PR 2, com #79, #81, #80 e #78 |
| 22/12/2026 00:07 | Como seguir daqui em diante           | Seguir pelos caminhos recomendados, registrando tudo, sem interromper mais a entrega com perguntas                                             |

## Escolhidas pelo caminho recomendado

### Qual caminho fecha os sete alertas (22/12/2026, 01:05)

- **Questão**: a issue manda avaliar uma versão do plugin sem o `aws-sdk` v2 ou a troca do plugin pelo que o Floci precisa.
- **Opções**: 1) tirar o plugin e ligar `SLS_AWS_SDK=3` na configuration `floci`; ganha: as três cópias saem do lock e o alerta #4, sem versão corrigida, fecha; 2) subir o plugin; perde: não há versão sem o `aws-sdk` v2 nem release com o `adm-zip` corrigido; 3) override do `adm-zip` e do `uuid`; perde: o `aws-sdk` v2 e o alerta #4 ficariam.
- **Escolhida**: 1, provada no Floci antes de editar os demais arquivos. **Fonte**: o retorno do agente de mapeamento (`pnpm view serverless-localstack`, a master do plugin e a documentação do Serverless, `deploying.md`).

### A prova antes da mudança (22/12/2026, 01:08)

- **Questão**: o caminho nunca tinha rodado no repositório (`git grep SLS_AWS_SDK` vazio na `main`).
- **Opções**: 1) mudar só a configuration `floci` e o `serverless.yml` do `access`, implantar e rodar o smoke dele; ganha: se falhar, nada mais foi editado; 2) editar tudo antes; perde: uma falha pediria desfazer 30 arquivos.
- **Escolhida**: 1. O deploy do `access` passou, a pilha `access-local` do Floci ficou em `UPDATE_COMPLETE` às 04:08 UTC, e o `pnpm nx smoke access` passou com 104 verificações. **Fonte**: a saída do deploy e do smoke e o `DescribeStacks` do Floci.

### O alcance da prova depois da mudança (22/12/2026, 01:19)

- **Questão**: o mapa pedia a prova também num serviço Go e num consumidor SQS.
- **Opções**: 1) implantar o `backoffice-bff` (Go) e o `run-consumer` (SQS) com a mudança completa; ganha: cobre os três tipos de `serverless.yml`; 2) só o `access`; perde: os templates Go e de consumidor ficariam sem prova.
- **Escolhida**: 1. As pilhas `backoffice-bff-local` e `run-consumer-local` ficaram em `UPDATE_COMPLETE` (04:18 e 04:19 UTC), e o `nx-serverless:test` passou (300 testes). **Fonte**: a saída dos deploys e o `DescribeStacks` do Floci.

### O comentário do porquê (22/12/2026, 01:10)

- **Questão**: a variável entra no objeto que a função devolve, e o comentário não pode ficar no corpo.
- **Opções**: 1) uma constante com nome (`SERVERLESS_AWS_SDK_V3`) e o `WHY:` acima dela; ganha: segue a regra de comentário do repositório; 2) o comentário ao lado da chave; perde: fica dentro do corpo da função.
- **Escolhida**: 1. **Fonte**: o `AGENTS.md` da raiz ("O código se explica pelos nomes").

### Pós-merge (22/12/2026, 10:48)

- A issue entrou no PR #101, o lote 2, com a #83, a #79, a #81, a #80 e a #78. A esteira rodou na máquina em partes, por memória; o e2e (322 verdes), o smoke do BFF e o `flociTest` do `board-consumer` passaram; a análise do Sonar do PR ficou com o gate OK (cobertura nova de 92,9%, duplicação de 1,2% e nenhum achado, depois de corrigir os dois achados da primeira análise).
- O PR entrou na `main` por rebase (às 10:48 (`914172ecb`), com 92 commits), com os checks verdes, e a issue fechou com o `Target date` de 22/12/2026. Os alertas do `aws-sdk` (#4), do `uuid` (#5) e do `adm-zip` (#6, #7, #8, #19 e #23) estão `fixed`.
- As worktrees do lote foram para a lixeira, e as branches locais foram apagadas.
