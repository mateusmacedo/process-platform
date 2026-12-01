# 05. Paralelismo, capacidade e coleções

Estado: não iniciada | Depende de: 03 | Itens do levantamento: 4, 6

## Objetivo

Fechar a entrega 2 da proposta (seção 9): os dois ramos do exemplo rodam, a revisão abre uma vez depois de ambos, a coluna cheia faz o cartão mostrar "aguardando vaga", a vaga liberada faz o processo avançar uma vez, e a disputa pela última vaga respeita o limite. Trazer também a iteração por coleção ("para cada", com teto de concorrência) e o laço declarado com limite de iterações e saída por esgotamento. O paralelo em si já executa desde a 03 (paridade, P07); aqui ele é aceito junto da capacidade.

## Estado atual (com evidência: caminho de arquivo)

- WIP rígido só barra movimento de pessoa; na 03, o marco pedido pelo processo ignora o WIP rígido (lacuna declarada no plano 03). Não existem "aguardando vaga", retentativa ao liberar vaga, reconciliador nem espera com prazo (item 4).
- Contador atômico e `409 column_wip_limit` para movimento de pessoa: feitos na 01.
- Iteração: não existe "para cada" nem campo de lista; retrabalho só por ligação de volta, com teto de 1000 passos no motor do navegador (item 6; `shared/process/engine*.ts`, retirado na 03, e o equivalente compilado na 02).
- Tipos de dado das etapas: número, sim ou não e texto, data como texto (ADR 0019); não há lista.
- `Parallel` e `Map` com `MaxConcurrency` provados no Floci na 00.4.

## Escopo

### Backend (serviço, contexto, porta, adaptador, rotas /v1 com códigos de erro)

- Contexto `board`: `CapacityWait` (cartão, marco, coluna, `runId`, `activationId`, prazo), criada na mesma transação em que o `ApplyMilestone` encontra a coluna cheia, com `onAutomatedMoveAtCapacity: "wait"` no vínculo (proposta, seção 3). A ativação fica "aguardando capacidade" e o token do marco só é confirmado quando o movimento entra.
- Retentativa: a saída de um cartão da coluna (evento `card.moved.v1` lido do stream) tenta a espera mais antiga daquela coluna, com condição, uma por vaga. Reconciliador agendado recupera avisos perdidos. Prazo vencido: falha visível no cartão com ação de tentar de novo (a intervenção definida chega na 06).
- Contexto `process`: tipo de nó "para cada" (fonte: um campo de lista; teto de concorrência; atividade por item; resultados por chave), compilado em `Map` com `MaxConcurrency`, uma `activationId` por item; laço declarado (origem, destino, limite de iterações, saída por esgotamento), compilado com contador na entrada do estado e `Choice`. O simulador e a validação acompanham.
- Rotas: nenhuma nova. `GET /v1/runs/{id}` passa a mostrar ativações aguardando capacidade e as iterações; `PUT /v1/boards/{id}/bindings/{key}` aceita `onAutomatedMoveAtCapacity`.
- Erros novos: `422` em `issues` para laço sem limite, "para cada" sem fonte de lista ou teto acima do máximo.

### BFF (rotas, allowlist, o que repassa)

- Nada novo (rotas já liberadas). Conferir que a allowlist não precisa mudar.

### Painel (tela, rota, item de menu, permissão, estados carregando/vazio/erro)

- Cartão: estado "aguardando vaga" com coluna, ocupação, limite, desde quando e prazo (proposta, seção 1, "Para quem acompanha").
- Configuração do vínculo: opção do que fazer quando o destino automático está cheio.
- Editor: bloco "Para cada" e configuração de laço declarado, com erros por nó vindos da API.
- Diagrama da execução: iterações e ramos com estado próprio.

### Infra (o que é Terraform e em qual camada L0-L6; o que é serverless.yml; parâmetros SSM novos no caminho canônico)

- `serverless.yml`: consumidor das saídas de coluna (pelo stream ou pela fila de eventos, conforme a P12) e agenda do reconciliador de esperas. Sem recurso novo de Terraform.

### Retirada do TypeScript (o que sai do painel nesta entrega, por D2)

- Nada de regra resta no painel sobre isso depois da 03. Sai, se ainda existir, o aviso de "acima do limite" calculado no painel para movimentos automáticos.

## Fora de escopo

- Intervenção aberta por vencimento da espera (06).
- Limite de concorrência agregado por conector (07).
- Notificação em tempo real da vaga liberada (08).

## Passos

- [ ] 05.1 Resolver com o mantenedor P25 e P26. Pronto quando registradas e, a P26, num ADR que atualiza o ADR 0019.
- [ ] 05.2 Núcleo: `CapacityWait` e as regras de fila por coluna (mais antiga primeiro). Pronto quando `pnpm nx test workflow-core` passa com cobertura acima de 90%.
- [ ] 05.3 `ApplyMilestone` com a coluna cheia cria a espera na mesma transação; `onAutomatedMoveAtCapacity` no vínculo. Pronto quando os testes cobrem coluna cheia e coluna com vaga.
- [ ] 05.4 Retentativa na liberação de vaga, uma espera por vaga, com condição. Pronto quando o teste mostra o processo avançando uma vez só.
- [ ] 05.5 Reconciliador de esperas e prazo vencido. Pronto quando o teste recupera um aviso perdido e vence uma espera.
- [ ] 05.6 Teste de integração com o Floci: coluna cheia, duas vagas liberadas ao mesmo tempo, duas esperas; cada uma avança uma vez. Pronto quando passa.
- [ ] 05.7 Tipo de dado lista (P26) nas etapas e no dialeto CEL (conformidade de 02.6 ampliada). Pronto quando os casos novos passam.
- [ ] 05.8 "Para cada": catálogo, validação, simulador e compilador para `Map`. Pronto quando os testes de arquivo esperado e o teste de equivalência da 02.17 cobrem o tipo novo.
- [ ] 05.9 Laço declarado (P25): catálogo, validação, simulador e compilador; o publicador recusa ligação de volta não declarada com uma correção sugerida. Pronto quando os testes cobrem limite atingido e saída por esgotamento.
- [ ] 05.10 Contrato, implantação e smoke (coluna cheia e liberação). Pronto quando `pnpm nx smoke workflow` passa.
- [ ] 05.11 Conferir a allowlist do BFF. Pronto quando nada falta e `pnpm nx test backoffice-bff` passa.
- [ ] 05.12 Painel: estado "aguardando vaga" no cartão e a opção no vínculo. Pronto quando os testes de unidade cobrem o estado.
- [ ] 05.13 Painel: "Para cada" e laço declarado no editor; iterações no diagrama. Pronto quando os testes de unidade passam.
- [ ] 05.14 E2E (P05) da espera por vaga e de um processo com "para cada". Pronto quando `pnpm nx e2e backoffice-e2e` passa.
- [ ] 05.15 Conferência pela tela, no navegador, com o Floci: o roteiro da entrega 2 (seção 9). Pronto quando anotado no Registro e a validação de fechamento passou.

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
pnpm nx deploy workflow
pnpm nx smoke workflow
~/.claude/bin/heavy-run 'pnpm nx e2e backoffice-e2e'
```

## Critérios de aceite (ligados à seção 9 da proposta quando couber)

- Entrega 2 da seção 9 inteira, demonstrada pela tela no Floci.
- "Para cada" respeita o teto de concorrência (contado no Floci, como na 00.4).
- Laço declarado para no limite e segue pela saída de esgotamento.

## Riscos e como voltar atrás

- **Coluna disputada**: a fila de esperas por coluna concentra escrita; medir com a carga da proposta (seção 3).
- **Grafos antigos com ligação de volta** deixam de publicar (P25): dados locais são descartáveis; a mensagem do erro indica a correção.
- **Limite de 256 KiB por estado** com coleções grandes (proposta, seção 5): o "para cada" recebe a lista por referência no S3 acima do orçamento.
- Voltar atrás: `git revert`; a opção `onAutomatedMoveAtCapacity` volta a ignorar o WIP como na 03.

## Decisões pendentes (com recomendação)

- **P25** ligação de volta não declarada: (recomendado) a publicação recusa e sugere o laço declarado. Alternativa: aceitar com limite padrão (1000, como o motor antigo), menos explícito.
- **P26** tipo lista: (recomendado) lista de valores de um tipo simples, com tamanho máximo, ampliando o ADR 0019 por um ADR novo. Alternativa: lista de objetos com campos (mais poder, mais tela).

## Registro

- 01/12/2026: plano criado.
