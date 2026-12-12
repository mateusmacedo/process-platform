# 06. Sinais, pausa, intervenções e subprocessos

Estado: não iniciada | Depende de: 03 | Itens do levantamento: 8, 9

## Objetivo

Dar ao backend as capacidades de controle que o painel não tinha: sinais externos deduplicados, temporizador real, pausa em ponto seguro e retomada, intervenções com resoluções, `run.lifecycle` de duas dimensões, subprocesso como execução filha de uma versão publicada resolvida no backend, propagação de cancelamento e compensação explícita (proposta, seções 4 e 7). Cada capacidade operada por pessoas chega com a tela.

## Estado atual (com evidência: caminho de arquivo)

- Depois da 03 (paridade, P07): espera por evento e temporizador são concluídos por uma pessoa; pausa só bloqueia decisões; subprocesso é cópia congelada embutida na máquina da mãe; cancelamento não tem compensação.
- No painel antes da 03: pausar, retomar e cancelar no motor do navegador, com e2e só de cancelar (item 8); subprocesso com versão publicada fixa, cópia congelada, até 5 níveis, CEL nas entradas e saídas, sem e2e (item 9).
- `states:startExecution.sync:2` e `Wait` provados (ou não) no Floci na 00.5 e na 00.2.
- Não existem sinais externos, intervenções, pausa em ponto seguro, `run.lifecycle` de duas dimensões, execução pai-filho própria nem propagação de cancelamento (itens 8 e 9).

## Escopo

### Backend (serviço, contexto, porta, adaptador, rotas /v1 com códigos de erro)

- Contexto `run`: `lifecycle` (início pendente, ativa, pausa solicitada, pausada, em cancelamento, encerrada) e, por ativação, executando, aguardando pessoa, sinal, capacidade ou intervenção (proposta, seção 7, último parágrafo); `Signal` deduplicado por identificador, validado contra a ativação de destino e com entrega registrada; `Intervention` e `Resolution` (repetir etapa segura, pular, confirmar resultado, reatribuir, verificar efeito incerto); relação pai-filho; política de propagação de cancelamento; compensação ligada à execução original.
- Contexto `process`: compilador com espera por sinal real (callback correlacionado), temporizador `Wait` por data ou intervalo, portões de pausa antes de cada novo despacho (proposta, seção 7, "Pausa com ramos em andamento"), subprocesso como `startExecution.sync:2` da versão publicada referenciada (resolvida e congelada na publicação), `Catch` com política de intervenção, atividade compensatória. Versões publicadas antes continuam com a semântica da época (imutáveis, P27).
- Rotas:

| Rota                                                          | Permissão                                         | Retorno e erros                                                                      |
| ------------------------------------------------------------- | ------------------------------------------------- | ------------------------------------------------------------------------------------ |
| `POST /v1/runs/{id}/signals`                                  | `executions:manage` ou credencial de sistema (07) | `202` com recibo; mesma identificação devolve o recibo; `409 activation_not_waiting` |
| `POST /v1/runs/{id}/pauses`, `POST /v1/runs/{id}/resumptions` | `executions:manage`                               | `202`; estado "pausa solicitada" até o ponto seguro                                  |
| `GET /v1/workspaces/{ws}/interventions?state=open`            | `executions:read`                                 | intervenções abertas                                                                 |
| `POST /v1/runs/{id}/interventions/{activationId}/resolutions` | `executions:manage`                               | `409 intervention_resolved`, `422 resolution_not_allowed`                            |
| `GET /v1/runs/{id}/children`                                  | `executions:read`                                 | execuções filhas                                                                     |

- As expirações da 04 (tarefa) e da 05 (espera por vaga) ganham a política "abrir intervenção". A tarefa humana ganha também a política "reatribuir" no vencimento, que saiu da 04 em 12/12/2026 (relatório de decisões da 04): as duas pedem o mesmo campo de política no nó e uma mensagem do `run` para o `task` que não fecha a etapa; na 04, o vencimento só segue o caminho `expired`.

### BFF (rotas, allowlist, o que repassa)

- Allowlist das rotas novas, com `Idempotency-Key`.

### Painel (tela, rota, item de menu, permissão, estados carregando/vazio/erro)

- Tela nova "Intervenções" (rota `/processos/intervencoes`, a criar pelo guia de página nova `docs/guides/backoffice-nova-pagina.md`), item de menu com `permission: 'executions:read'` e ações com `executions:manage`. Estados: carregando, vazio ("Nenhuma intervenção aberta"), erro.
- Cartão e tela de execução: ciclo de vida e estado de cada ativação; "pausa solicitada" separada de "pausada"; ação "registrar sinal" na espera por evento; prazo do temporizador.
- Diagrama (ADR 0017): navegação entre execução mãe e filhas.
- Editor: propriedades de sinal (correlação, prazo, caminho de vencimento), temporizador (data ou intervalo), subprocesso (versão, mapeamentos, propagação de cancelamento), política de falha (intervenção) e compensação.

### Infra (o que é Terraform e em qual camada L0-L6; o que é serverless.yml; parâmetros SSM novos no caminho canônico)

- L1: a role das máquinas ganha `states:StartExecution`, `DescribeExecution`, `StopExecution` sobre as máquinas do prefixo e o acesso a eventos gerenciados que o `.sync:2` exige (conferir na prova da 00.5 o que o Floci pede).
- `serverless.yml`: Lambda do portão de pausa (ou estado `Task` de leitura na tabela, a decidir no passo 06.5).

### Retirada do TypeScript (o que sai do painel nesta entrega, por D2)

- Nada de regra resta no painel depois da 03. Sai a explicação na tela de que temporizador e espera por evento são concluídos por pessoa, nas versões novas.

## Fora de escopo

- Sinal enviado por sistema externo com credencial própria (07 define a identidade das integrações).
- Notificação em tempo real (08).

## Passos

- [ ] 06.1 Resolver com o mantenedor P27 e a política padrão de propagação de cancelamento. Pronto quando registradas.
- [ ] 06.2 Núcleo: ciclo de vida de duas dimensões e estados de ativação. Pronto quando `pnpm nx test workflow-core` passa com cobertura acima de 90%.
- [ ] 06.3 Sinais: modelo, deduplicação, validação da ativação, rota e compilação da espera correlacionada com prazo e caminho de vencimento. Pronto quando os testes cobrem sinal duplicado, atrasado e para ativação errada.
- [ ] 06.4 Temporizador real: `Wait` por data ou intervalo no compilador e no simulador. Pronto quando o teste de integração espera um intervalo curto no Floci.
- [ ] 06.5 Pausa em ponto seguro: portões antes de novos despachos, "pausa solicitada" até todos os ramos em curso chegarem ao ponto seguro, retomada liberando os portões; prazos seguem a política publicada. Pronto quando o teste de integração pausa uma execução com dois ramos em andamento.
- [ ] 06.6 Intervenções: `Catch` com política de intervenção, modelo, consulta e resoluções. Pronto quando os testes cobrem cada resolução e a resolução repetida.
- [ ] 06.7 Expiração de tarefa (04) e de espera por vaga (05) abrindo intervenção. Pronto quando os dois testes passam.
- [ ] 06.8 Subprocesso pai-filho: referência à versão publicada resolvida e congelada na publicação, `startExecution.sync:2`, registro pai-filho, limite de 5 níveis na validação. Pronto quando o teste de integração roda mãe e filha e a mãe lê a saída mapeada (CEL).
- [ ] 06.9 Propagação de cancelamento e compensação: cancelar a mãe cancela ou deixa terminar a filha conforme a política; atividade compensatória registrada na execução original (proposta, seção 7, última linha da tabela). Pronto quando os testes cobrem as duas políticas e a compensação.
- [ ] 06.10 Contrato, implantação e smoke (sinal, pausa, retomada, intervenção). Pronto quando `pnpm nx smoke workflow` passa.
- [ ] 06.11 BFF: allowlist. Pronto quando `pnpm nx test backoffice-bff` passa.
- [ ] 06.12 Painel: ciclo de vida e estados de ativação no cartão e na execução. Pronto quando os testes de unidade cobrem cada estado.
- [ ] 06.13 Painel: ação de registrar sinal, prazo do temporizador e "pausa solicitada". Pronto quando os testes de unidade passam.
- [ ] 06.14 Painel: tela "Intervenções" com menu, permissão e estados. Pronto quando os testes da tela passam.
- [ ] 06.15 Painel: navegação mãe e filha no diagrama; propriedades novas no editor. Pronto quando os testes de unidade passam.
- [ ] 06.16 E2E (P05): pausar e retomar, resolver intervenção, subprocesso de ponta a ponta (lacuna de e2e do item 9). Pronto quando `pnpm nx e2e backoffice-e2e` passa.
- [ ] 06.17 Documentação: atualizar o ADR 0017 (diagrama com execuções filhas) e o guia de processos, se existir. Pronto quando `pnpm format:check` passa.
- [ ] 06.18 Conferência pela tela, no navegador, com o Floci: sinal, temporizador, pausa com ramos, intervenção, mãe e filha com cancelamento. Pronto quando anotado no Registro e a validação de fechamento passou.

## Validação (comandos exatos do repo, um por vez; smoke no Floci; e2e)

```bash
~/.claude/bin/heavy-run 'pnpm nx affected -t lint'
~/.claude/bin/heavy-run 'pnpm nx affected -t test'
~/.claude/bin/heavy-run 'pnpm nx affected -t typecheck'
~/.claude/bin/heavy-run 'pnpm nx affected -t build'
~/.claude/bin/heavy-run './gradlew -Pcoverage :workflow-core:test :workflow-core:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run './gradlew -Pcoverage :workflow:test :workflow:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run 'pnpm nx run-many -t spotlessCheck -p workflow workflow-core'
~/.claude/bin/heavy-run 'pnpm format:check'
pnpm nx run infra-local:local:provision
pnpm nx deploy workflow
pnpm nx smoke workflow
~/.claude/bin/heavy-run 'pnpm nx e2e backoffice-e2e'
```

## Critérios de aceite (ligados à seção 9 da proposta quando couber)

- Consulta do histórico após cancelamento, com mãe, filha e compensação (parte da entrega 4 da seção 9).
- Pausa com ramos em andamento chega a "pausada" só no ponto seguro; retomada preserva as atividades concluídas (proposta, seção 7).
- Sinal repetido não gera segunda entrega.

## Riscos e como voltar atrás

- **`.sync:2` no Floci**: se a prova da 00.5 falhar, o subprocesso continua embutido (cópia congelada) e a execução filha fica como lacuna apresentada ao mantenedor.
- **Portões de pausa** acrescentam transições e custo por etapa (proposta, seção 8); medir na 08.
- Voltar atrás: `git revert`; versões publicadas antes continuam com a semântica antiga.

## Decisões pendentes (com recomendação)

- **P27** semântica nova de temporizador, espera por evento e subprocesso: (recomendado) vale só para versões publicadas depois desta entrega; as anteriores terminam com a semântica da época (imutabilidade, proposta seção 1, "Para quem modela"). Alternativa: republicar tudo (dados locais são descartáveis, mas a regra de imutabilidade ficaria com exceção).
- Propagação de cancelamento padrão: (recomendado) cancelar a filha junto; o autor pode escolher "deixar terminar".
- **P48** motor de execução (decidido na 00): esta entrega foi escrita para o Step Functions, em que pausa em ponto seguro (portões), intervenções (`Catch` e resoluções) e subprocesso (`startExecution.sync:2`) são código nosso. Com Operaton, sinais e mensagens correlacionados, temporizador, call activity com versão fixa (`versionTag`, a conferir) e a modificação de instância (mover ou repetir passo) são nativos, e a entrega encolhe para modelo, rotas, telas e o mapeamento; com Temporal, sinais, updates, pausa, temporizador e child workflow são nativos. Se a P48 não for o Step Functions, o primeiro passo é revisar 06.3 a 06.9 e a infra conforme o ADR do motor (00.11); modelo, rotas e telas não mudam. Candidatas e ressalvas: `pesquisa-open-source.md`.

## Registro

- 01/12/2026: plano criado.
- 01/12/2026: dependência da P48 (motor) anotada; nenhum passo mudou.
