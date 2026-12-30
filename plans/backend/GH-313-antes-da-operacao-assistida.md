# GH-313: correções que vêm antes da Operação assistida

Estado: aprovado em 29/12/2026, às 22:34; pacote 1 em preparo, nenhum código começou | Milestone: [Maturidade do produto](https://github.com/mateusmacedo/process-platform/milestone/38) | Pontos: 45, mais a medida da #355, sem estimativa própria | Relatório: [GH-313-relatorio-de-decisoes.md](./GH-313-relatorio-de-decisoes.md)

Ordem dada pelo mantenedor em 29/12/2026, às 19:04: terminar a conferência dos 801 critérios, fazer estas sete correções e só então retomar a Operação assistida ([#275](https://github.com/mateusmacedo/process-platform/issues/275)). O escopo e os critérios de aceite estão em cada issue; aqui ficam a evidência, a ordem, os passos e os riscos.

## Por que estas sete

| Correção                                                                                   | Parte da 35 | O que muda para ela                                                      |
| ------------------------------------------------------------------------------------------ | ----------- | ------------------------------------------------------------------------ |
| [#322](https://github.com/mateusmacedo/process-platform/issues/322) espaço excluído        | #276        | A configuração e as sugestões do serviço novo param com o espaço         |
| [#334](https://github.com/mateusmacedo/process-platform/issues/334) trace limpo na origem  | #276, #277  | O serviço novo nasce sem mandar endereço nem identificador no trace      |
| [#326](https://github.com/mateusmacedo/process-platform/issues/326) falha do `access`      | #276        | O cliente do `access` do serviço novo nasce com os erros certos          |
| [#325](https://github.com/mateusmacedo/process-platform/issues/325) pedido repetido        | #278        | Criar o processo a partir da descrição não cria dois numa nova tentativa |
| [#352](https://github.com/mateusmacedo/process-platform/issues/352) formulários            | #279        | Regra sugerida que cita opção inexistente não publica                    |
| [#353](https://github.com/mateusmacedo/process-platform/issues/353) simulação com exemplos | #280        | Os seis casos têm onde guardar e aplicar os dados                        |
| [#355](https://github.com/mateusmacedo/process-platform/issues/355) painel, só a medida    | #280, #282  | Só a parte da medida: o tempo de tela e a desistência passam a existir   |

## Pacotes, um PR cada

| Ordem | Pacote                                  | Issues                                                | Espera                                                              |
| ----- | --------------------------------------- | ----------------------------------------------------- | ------------------------------------------------------------------- |
| 1     | Espaço excluído e trace                 | #322 e #334                                           | Nada                                                                |
| 2     | Simulação, criação de processo e medida | #353, a parte do `process` da #325 e a medida da #355 | Nada                                                                |
| 3     | Formulários                             | #352                                                  | Nada                                                                |
| 4     | Acesso                                  | #326 e a parte do `access` da #325                    | A #331 e a #332 na `main`, que editam o `access` e os clientes dele |

O pacote 4 passa para a frente assim que a #332 entrar. A Operação assistida volta depois dos quatro. A #355 continua aberta depois do pacote 2, com o contraste, a janela comum, as consultas do cartão e a reatribuição.

## Pacote 1: espaço excluído e trace

Evidência na `main` em `dd53f8073`:

- `workspace.deleted.v1` vai só para a fila do `run` (`infra/terraform/envs/local/data/main.tf:300`). A referência do consumo é a `WorkspaceDeletedRoute` do worker do `run`.
- `FindActiveInboundClient` (`integration`) só confere se a integração aceita mensagens, e não o espaço. `RunScheduledAutomations` (`board`) só confere se a automação está ligada.
- No `integration` rodam sozinhas a entrega e a varredura de webhooks; no `board`, a varredura das agendas e o reconciliador. No `task` e no `access` só há a publicação da outbox. O `process` não tem função agendada.
- O coletor deixa passar 25 chaves de atributo (`collector.yaml`, `allowed_keys`). Em Go, cada serviço monta o próprio exportador (`tracing.go` do `backoffice-bff` e do `activity-worker`); em Java, a exportação é a da extensão do Quarkus, com a `packages/tracing`.

Passos:

- [x] 1.1 Reproduzir: espaço excluído com evento externo aceito, agenda disparada e webhook enviado. Pronto quando os três testes falham pelo motivo certo.
- [x] 1.2 `integration`: consumir a exclusão, desligar as integrações e as assinaturas do espaço, remover a credencial de máquina e recusar entrega pendente. Pronto quando a mensagem repetida não muda nada e os três testes passam.
- [x] 1.3 `board`: consumir a exclusão, desligar as automações agendadas e recusar o cartão pedido por evento de espaço excluído. Pronto quando a agenda vencida no intervalo não dispara.
- [x] 1.4 Terraform: os destinos novos do evento, com o teste do módulo. Pronto quando o `validate` e o `test` passam.
- [x] 1.5 Checagem da esteira: serviço com função agendada, entrada de máquina ou saída para fora, sem consumo da exclusão, reprova. Pronto quando a checagem acusa um caso de teste e aprova o repositório.
- [x] 1.6 Trace: a lista de atributos permitidos num arquivo só, lida pelo Java, pelo Go e pelo coletor, com a limpeza antes da exportação. Pronto quando o span em memória não tem endereço, query nem identificador, e a divergência entre as listas reprova.
- [x] 1.7 Observabilidade, adendo ao ADR 0046 e guias. Pronto quando a recusa por espaço excluído aparece em log e medida, com teste.

## Pacote 2: simulação, criação de processo e medida

Evidência:

- O contrato da simulação já aceita `input` e `answers`; a tela manda `input` vazio (`simulation-dialog.tsx`, `NO_EXAMPLE_DATA`).
- `GET .../draft/revisions` existe, e nenhuma tela a chama.
- No `process`, 10 das 12 rotas `POST` não aceitam a chave de repetição: três criam (processo, conexão e parceiro), três mudam a situação (arquivar, restaurar e desativar versão) e quatro só calculam (`contract-readings`, `schema-conversions`, `simulations` e `validations`, cujos casos de uso não têm escrita).
- Não existe lib comum da chave: `board`, `run`, `task`, `integration` e `process` têm cada um a sua `IdempotencyKey` e os seus recibos.
- O canal `client-events` do BFF aceita três tipos, todos de erro.

Passos:

- [ ] 2.1 Dados de exemplo: conjuntos com nome, guardados por processo, com o formulário do início e o das etapas. Pronto quando a simulação percorre o caminho que os dados determinam, no navegador.
- [ ] 2.2 Revisões do rascunho: lista com autor e data, comparação e volta a uma revisão, que cria outra. Pronto quando nenhuma revisão se perde.
- [ ] 2.3 Lib comum da chave e do recibo, usada pelo `process` agora e pelo `access` no pacote 4. A passagem dos outros quatro serviços para ela não está em nenhuma issue e fica para o mantenedor decidir.
- [ ] 2.4 Chave nas rotas do `process` que gravam, no contrato, no serviço, no BFF e no painel, com a lista das que só calculam e a checagem da esteira.
- [ ] 2.5 Medida de tempo de tela e de ação abandonada pelo `client-events`. Pronto quando o BFF, a medida e o painel de observabilidade mostram o dado, sem conteúdo digitado.
- [ ] 2.6 Observabilidade, e2e, contratos, ADRs e guias.

## Pacote 3: formulários

Evidência: `FieldVisibilityRules` confere a chave do campo citado na regra, e não o valor da opção. A regra que cita uma opção renomeada passa.

- [ ] 3.1 Regra de opção: a validação lê as comparações com campo de escolha e recusa valor que não é opção, em toda expressão que cita o campo. Pronto quando renomear ou remover a opção impede a publicação e o erro aponta o campo.
- [ ] 3.2 Grupo de linhas: todos os tipos de campo, a condição e a conferência por API, no contrato, no `process`, no `run`, no `task` e no painel. Pronto quando cada tipo tem teste de preenchimento, conferência e leitura.
- [ ] 3.3 Incidente: a mesma conferência da tarefa ao resolver, com a exceção por permissão própria, justificativa e registro. Pronto quando valor recusado não conclui por nenhum caminho.
- [ ] 3.4 Observabilidade, e2e, contratos, ADR 0019 e guias.

## Pacote 4: acesso

Evidência:

- Nenhuma das 8 rotas `POST` do `access` aceita a chave: cinco criam, duas mudam a situação da pessoa e uma só resolve nomes.
- Os cinco `AccessGrants` trocam qualquer falha por erro interno.
- A #332 põe a repetição da consulta numa lib (`UnansweredQueries`, em `packages/rest-errors`) e mantém um cliente do `access` por serviço. O `401`, o `403` e o `503` entram no tratamento que vem depois dela, em cada `AccessGrants`.

Passos:

- [ ] 4.1 Reproduzir os dois casos: criação repetida depois de queda de rede, e pedido em voo durante a saída da pessoa.
- [ ] 4.2 Chave nas rotas do `access` que gravam, com a lib do passo 2.3, no contrato, no serviço, no BFF e no painel.
- [ ] 4.3 Erros do `access` separados em `401`, `403` e `503`, nos cinco serviços e nos consumidores de fila, com o texto de cada caso na tela.
- [ ] 4.4 Medida e alerta da indisponibilidade, contratos, ADRs e guias.

## Pacote 5: espaço de trabalho ativo

Acrescentado pelo mantenedor em 30/12/2026, com a issue [#365](https://github.com/mateusmacedo/process-platform/issues/365) (13 pontos), para andar junto. A evidência, o escopo e os critérios estão nela.

- [ ] 5.1 Desenho: o levantamento de toda tela que usa o espaço ativo e a ordem com o pacote 4, em `GH-313-levantamento/desenho-espaco-ativo.md`. Os passos seguintes saem dele.

## Validação

- Antes de cada push: formatação, checagens de texto, `sync:check`, lint, tipos e compilação do que mudou, uma por vez. Testes, build, e2e e Sonar rodam na esteira.
- A conferência no Floci, pela tela, roda uma vez, com os quatro pacotes na `main`.
- `infra-local-platform` e a implantação do `access` esperam o aviso da sessão que conduz a "Access no ECS".

## Riscos

- **Contrato em cadeia no pacote 3**: o grupo de linhas passa por quatro serviços e pelo painel. Versão publicada antes continua valendo com a semântica gravada nela.
- **Corrida da exclusão**: o evento leva segundos para chegar. A conferência no momento do efeito cobre o intervalo.
- **Dois donos no mesmo módulo**: a #332 também muda `infra/terraform/modules/observability-stack/config`, onde fica a lista do coletor (passo 1.6). O `envs/local/data/main.tf` não cruza. A ordem dos merges é combinada antes de cada push.

## Registro

- **29/12/2026, 22:36**: escopo aprovado, com as sete correções. A #331 e a #332 estão na `main`, e o pacote 4 deixou de esperar. Worktree e branch do pacote 1 criadas; #313, #314, #322 e #334 em `In Progress`.
- **30/12/2026, 01:03**: as dez decisões da Operação assistida foram fechadas (relatório da GH-275). Pacote 1 começou pelo desenho, com o arquiteto. A #365 entrou como pacote 5.
- **30/12/2026, 01:56**: passos 1.1 e 1.4 prontos. Os 53 testes novos de `integration`, `board` e `run` falham pelo motivo previsto (`GH-313-levantamento/retornos/qa-1-1.md`), e a rota de situação do `access` está escrita. A checagem do 1.5 existe e reprova `board` e `integration` até o 1.2 e o 1.3 entrarem. Da #365, as telas têm commit local, e os testes estão em andamento. O desenho do pacote do acesso está pronto.
- **30/12/2026, 06:06**: passos 1.2, 1.3, 1.5, 1.6 e 1.7 prontos; a #366, achada no caminho, vai no mesmo pacote. Os testes de `integration`, `board`, `run`, `access` e das libs passam pelo Gradle. Um revisor independente leu o pacote, e os achados foram corrigidos com teste antes. Cada proteção foi desligada, uma por vez, e o teste dela caiu; a única que não caía (a contagem única na troca de versão, B8) ganhou sete testes. Falta a esteira e a conferência no Floci, que roda no fim com os pacotes na `main`.
- **30/12/2026, 07:15**: PR #367 em rascunho. A primeira rodada da esteira reprovou no E2E (defeito real do painel, entrada 63) e no Sonar (102 achados, entrada 64); os dois corrigidos na causa. No pacote 4, os cinco serviços traduzem a falha do `access`, e a espera do `run/worker` passa com o histórico antigo.
