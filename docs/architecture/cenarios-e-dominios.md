# Cenários de negócio, contextos e testes

O que a plataforma faz, quais serviços cada operação envolve, quais assuntos de negócio os testes usam como exemplo e quais outros cabem nela.

**Os serviços não têm código de compra, contrato ou admissão.** O negócio entra como dado: o desenho do processo, os campos, as mensagens e o quadro. Por isso, um assunto novo que usa só os blocos existentes não pede código.

- [Contextos e operações](#contextos-e-operações)
- [Operações que cruzam contextos](#operações-que-cruzam-contextos)
- [Cenários que os testes percorrem](#cenários-que-os-testes-percorrem)
- [Assuntos de negócio usados nos testes](#assuntos-de-negócio-usados-nos-testes)
- [Outros domínios que cabem](#outros-domínios-que-cabem)
- [Como refazer a contagem](#como-refazer-a-contagem)

## Contextos e operações

Contagem de 27/12/2026. As rotas são as do OpenAPI de cada serviço. Os casos somam o serviço, o núcleo dele e as libs só dele; teste parametrizado conta como um.

| Contexto                                                                          | Operações principais                                                                                 | Rotas      | Casos de teste |
| --------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------- | ---------- | -------------- |
| Acesso ([`access`](../../apps/backend/access/openapi/openapi.yaml))               | pessoas, espaços, papéis, grupos, convites, atributos do membro                                      | 26         | 605            |
| Quadro ([`board`](../../apps/backend/board/openapi/openapi.yaml))                 | cartões, colunas e limites, relações, anexos, automações, vínculo com o processo                     | 81         | 1.999          |
| Processo ([`process`](../../apps/backend/process/openapi/openapi.yaml))           | desenhar, validar, simular, publicar, comparar versões, conexões, parceiros                          | 30         | 2.464          |
| Execução ([`run`](../../apps/backend/run/openapi/openapi.yaml))                   | iniciar, pausar, retomar, cancelar, sinal, mensagem, intervenção, atividade avulsa, migrar de versão | 24         | 2.082          |
| Tarefa ([`task`](../../apps/backend/task/openapi/openapi.yaml))                   | assumir, devolver, reatribuir, decidir, prioridade, arquivos                                         | 13         | 786            |
| Integração ([`integration`](../../apps/backend/integration/openapi/openapi.yaml)) | webhooks de saída, entrega e reenvio, entrada de eventos por token de máquina                        | 12         | 575            |
| Conectores (`activity-worker`)                                                    | chamada HTTP e envio de e-mail pedidos pelo processo                                                 | sem API    | 177            |
| BFF ([`backoffice-bff`](../../apps/backend/backoffice-bff/openapi/openapi.yaml))  | sessão, repasse das rotas dos serviços, tempo real                                                   | 2 próprias | 312            |
| Painel (`backoffice`)                                                             | todas as telas                                                                                       | sem API    | 6.313          |
| Painel no navegador (`backoffice-e2e`)                                            | os fluxos das telas, com os serviços simulados                                                       | sem API    | 585            |

As libs comuns, os contratos, o plugin `nx-serverless` e o Terraform somam mais 616 casos. O total é de cerca de 16.500 casos em 2.100 arquivos, dos quais 244 são casos de conformidade com a BPMN 2.0 ([`process-graph`](../../packages/process-graph/src/test/resources/conformance/requirements.tsv)).

## Operações que cruzam contextos

Um serviço só muda outro por mensagem ([ADR 0024](../adr/0024-consulta-entre-servicos-e-operacoes-por-mensagem.md)). A lista completa das mensagens, com o corpo de cada uma, está em [`packages/contracts`](../../packages/contracts/README.md).

| Operação                                        | Caminho                                           | Mensagens                                                                                                                         |
| ----------------------------------------------- | ------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------- |
| Iniciar o processo pelo cartão                  | quadro → execução → tarefa                        | `run.start-requested`, `task.dispatched`                                                                                          |
| Iniciar o processo por tempo, sinal ou mensagem | execução → quadro → execução                      | `binding.activated`, `card.start-requested`, `run.start-requested`                                                                |
| Decidir uma tarefa                              | tarefa → execução e quadro                        | `task.decided`, `run.decision-rejected`                                                                                           |
| Concluir a etapa pelo cartão filho              | quadro → tarefa → execução                        | `task.completion-requested`, `task.decided`                                                                                       |
| Mover o cartão num marco do processo            | execução → quadro → execução                      | `card.milestone-requested`, `card.milestone-applied`, `card.capacity-wait-expired`                                                |
| Pausar, retomar e encerrar                      | execução → tarefa e quadro                        | `run.paused`, `run.resumed`, `run.closed`, `task.withdrawn`                                                                       |
| Migrar uma execução de versão                   | execução → quadro → execução, e execução → tarefa | `card.run-swap-requested`, `card.run-swapped`, `run.migrated`                                                                     |
| Receber um evento de fora                       | integração → quadro ou execução                   | `card.create-requested`, `run.external-signal-requested`, `run.signal-publication-requested`, `run.message-publication-requested` |
| Avisar um sistema de fora                       | execução → integração → sistema que assina        | `run.message-sent`, `integration.webhook-event`                                                                                   |
| Chamar um serviço ou enviar e-mail              | execução → conectores                             | atividades `http.request.v1` e `email.send.v1`                                                                                    |
| Excluir um espaço                               | acesso → execução                                 | `workspace.deleted`                                                                                                               |

## Cenários que os testes percorrem

Os testes de tela abaixo percorrem a operação do ponto de vista de quem usa. As regras de cada uma têm testes próprios no núcleo do serviço.

| Cenário                                                        | Contextos                    | Testes de tela                                                                                                                                                                                                                                                                                                                                                                             |
| -------------------------------------------------------------- | ---------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| O cartão chega à coluna de início e começa o processo          | quadro, execução             | [`board-process`](../../apps/frontend/backoffice-e2e/src/board-process.spec.ts)                                                                                                                                                                                                                                                                                                            |
| Aprovar, rejeitar e pedir dados na decisão                     | tarefa, execução, quadro     | [`board-process-steps`](../../apps/frontend/backoffice-e2e/src/board-process-steps.spec.ts), [`process-approval-fields`](../../apps/frontend/backoffice-e2e/src/process-approval-fields.spec.ts)                                                                                                                                                                                           |
| Caixa de tarefas: quem vê, quem assume, prioridade e histórico | tarefa, acesso               | [`process-tasks`](../../apps/frontend/backoffice-e2e/src/process-tasks.spec.ts), [`process-task-assignment`](../../apps/frontend/backoffice-e2e/src/process-task-assignment.spec.ts), [`process-task-candidates`](../../apps/frontend/backoffice-e2e/src/process-task-candidates.spec.ts), [`process-task-history`](../../apps/frontend/backoffice-e2e/src/process-task-history.spec.ts)   |
| Etapa entregue num cartão filho                                | quadro, tarefa               | [`board-process-delegation`](../../apps/frontend/backoffice-e2e/src/board-process-delegation.spec.ts)                                                                                                                                                                                                                                                                                      |
| Processo que começa por horário, sinal ou mensagem             | processo, execução, quadro   | [`process-start-timer`](../../apps/frontend/backoffice-e2e/src/process-start-timer.spec.ts), [`process-start-signal`](../../apps/frontend/backoffice-e2e/src/process-start-signal.spec.ts), [`process-start-message`](../../apps/frontend/backoffice-e2e/src/process-start-message.spec.ts), [`board-event-bindings`](../../apps/frontend/backoffice-e2e/src/board-event-bindings.spec.ts) |
| Esperar a resposta ou o prazo, o que vier primeiro             | processo, execução           | [`process-event-gateway`](../../apps/frontend/backoffice-e2e/src/process-event-gateway.spec.ts), [`process-boundary-timer`](../../apps/frontend/backoffice-e2e/src/process-boundary-timer.spec.ts), [`process-run-timer`](../../apps/frontend/backoffice-e2e/src/process-run-timer.spec.ts)                                                                                                |
| Uma tarefa por item ou por pessoa, e o laço                    | processo, execução, tarefa   | [`process-for-each`](../../apps/frontend/backoffice-e2e/src/process-for-each.spec.ts), [`process-step-repetition`](../../apps/frontend/backoffice-e2e/src/process-step-repetition.spec.ts), [`process-loop`](../../apps/frontend/backoffice-e2e/src/process-loop.spec.ts)                                                                                                                  |
| Trocar mensagens e sinais entre execuções                      | processo, execução           | [`process-message-tasks`](../../apps/frontend/backoffice-e2e/src/process-message-tasks.spec.ts), [`process-run-messages`](../../apps/frontend/backoffice-e2e/src/process-run-messages.spec.ts), [`process-signals`](../../apps/frontend/backoffice-e2e/src/process-signals.spec.ts)                                                                                                        |
| Chamar outro processo e receber o resultado                    | processo, execução           | [`process-subprocess-run`](../../apps/frontend/backoffice-e2e/src/process-subprocess-run.spec.ts), [`process-called-data`](../../apps/frontend/backoffice-e2e/src/process-called-data.spec.ts)                                                                                                                                                                                             |
| Tratar erro de negócio, escalar e desfazer o que já foi feito  | processo, execução, tarefa   | [`process-errors`](../../apps/frontend/backoffice-e2e/src/process-errors.spec.ts), [`process-escalations`](../../apps/frontend/backoffice-e2e/src/process-escalations.spec.ts), [`process-compensation`](../../apps/frontend/backoffice-e2e/src/process-compensation.spec.ts)                                                                                                              |
| Resolver a falha de uma atividade automática                   | execução, conectores         | [`process-incidents`](../../apps/frontend/backoffice-e2e/src/process-incidents.spec.ts), [`process-run-activity-incidents`](../../apps/frontend/backoffice-e2e/src/process-run-activity-incidents.spec.ts)                                                                                                                                                                                 |
| Coluna cheia: o cartão espera a vaga                           | quadro, execução             | [`board-capacity-wait`](../../apps/frontend/backoffice-e2e/src/board-capacity-wait.spec.ts)                                                                                                                                                                                                                                                                                                |
| Migrar execuções abertas para a versão nova                    | execução, quadro, tarefa     | [`migration`](../../apps/frontend/backoffice-e2e/src/migration.spec.ts)                                                                                                                                                                                                                                                                                                                    |
| Automatizar o quadro sem processo                              | quadro                       | [`automations-create`](../../apps/frontend/backoffice-e2e/src/automations-create.spec.ts), [`automations-activity`](../../apps/frontend/backoffice-e2e/src/automations-activity.spec.ts)                                                                                                                                                                                                   |
| Receber eventos de fora e avisar outros sistemas               | integração, quadro, execução | [`inbound-integrations`](../../apps/frontend/backoffice-e2e/src/inbound-integrations.spec.ts), [`webhooks`](../../apps/frontend/backoffice-e2e/src/webhooks.spec.ts)                                                                                                                                                                                                                       |
| Administrar pessoas, papéis e espaços                          | acesso                       | [`access-people`](../../apps/frontend/backoffice-e2e/src/access-people.spec.ts), [`access-roles-invitations`](../../apps/frontend/backoffice-e2e/src/access-roles-invitations.spec.ts), [`workspace-access`](../../apps/frontend/backoffice-e2e/src/workspace-access.spec.ts)                                                                                                              |

## Assuntos de negócio usados nos testes

São nomes dentro de testes técnicos: servem de exemplo e não provam o assunto inteiro. RH e atendimento são os mais rasos.

| Assunto                | Exemplos nos testes                                              | O que exercitam                                                 |
| ---------------------- | ---------------------------------------------------------------- | --------------------------------------------------------------- |
| Compras (o mais usado) | "Compra de Notebook", "Aprovar a compra", cotação por fornecedor | aprovação, dados do pedido na tarefa, uma tarefa por fornecedor |
| Pedidos                | "Pedido chegou", "Pedidos do site", `pedido.recebido`            | evento de fora, mensagem que acha a execução certa              |
| Financeiro             | "Esperar pagamento", "Estornar o pagamento", "Abrir Cobrança"    | espera, desfazer etapas, processo chamado                       |
| Contratos              | "Revisar contrato", grupo "Jurídico"                             | fila de tarefas, posse, prioridade, grupos                      |
| RH                     | "Admissão", "Admissão da Marina", "Contratação"                  | catálogo e versões de processo, relações entre cartões          |
| Estoque e expedição    | "Sem estoque", "Separar o pedido"                                | erro de negócio, colaboração entre participantes                |
| Atendimento            | "Atender chamado", "Registrar chamado"                           | prioridade na caixa de tarefas, catálogo                        |

## Outros domínios que cabem

Avaliação feita a partir do que existe no código e nos testes. "Cabe" quer dizer que os blocos necessários existem; não há processo pronto desses assuntos.

| Domínio                                 | Cenário                                                 | Situação           | Por quê                                                                       |
| --------------------------------------- | ------------------------------------------------------- | ------------------ | ----------------------------------------------------------------------------- |
| Suporte de TI                           | chamado com prazo, escalação e aprovação de acesso      | cabe               | prazo na borda da tarefa, escalação e papéis                                  |
| Reembolso e contas a pagar              | formulário com nota, aprovação por valor, estorno       | cabe               | campo de arquivo, condição na conexão e compensação                           |
| RH completo                             | admissão, férias e desligamento com tarefas em paralelo | cabe               | caminhos paralelos, candidatos por grupo e cartões filhos                     |
| Manutenção e inspeção                   | rotina por horário, uma tarefa por item                 | cabe               | início por tempo e "Para cada"                                                |
| Qualidade e auditoria                   | não conformidade, plano de ação, nova verificação       | cabe               | laço com limite, anexos e histórico                                           |
| Crédito, seguros e propostas            | análise com muitas regras                               | cabe em parte      | as regras cabem em condições e scripts; a tabela de decisão é _roadmap_       |
| Jurídico com prazo legal                | contagem em dias úteis                                  | cabe em parte      | o prazo aceita data, duração e repetição, mas não há calendário de dias úteis |
| Atendimento direto ao público           | cliente externo preenche e acompanha                    | não cabe hoje      | toda tela exige login; de fora só entra sistema, pela integração              |
| Saldo de estoque, contabilidade e caixa | alto volume e saldo exato                               | não é o papel dela | o processo chama o sistema dono do saldo pela conexão HTTP                    |

## Como refazer a contagem

Na raiz do repositório, para um serviço Java, o painel e um serviço Go:

```bash
git grep -cP '@(Test|ParameterizedTest)\b' -- 'apps/backend/board/*Test.java' 'packages/board-persistence/*Test.java' | awk -F: '{ s += $NF } END { print NR, s }'
git grep -cP '^\s*(it|test)(\.each)?\(' -- 'apps/frontend/backoffice/src/*.spec.ts' 'apps/frontend/backoffice/src/*.spec.tsx' | awk -F: '{ s += $NF } END { print NR, s }'
git grep -cP '^func Test' -- 'apps/backend/activity-worker/*_test.go' | awk -F: '{ s += $NF } END { print NR, s }'
```

Cada linha mostra o número de arquivos e o de casos. A cobertura de cada projeto é cobrada pela esteira ([ADR 0015](../adr/0015-metas-de-qualidade-e-gate-obrigatorio.md)).
