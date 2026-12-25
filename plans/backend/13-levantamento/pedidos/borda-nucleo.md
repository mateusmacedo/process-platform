# Pedido ao agente `borda-nucleo`

Descrição: núcleo dos eventos de borda (fatias B1, B4, B5 e B2 da parte 2 da entrega 13), issues #189, #192, #193 e #190.

Escrito em: 25/12/2026 18:00; aberto às 18:20.

Projeto process-platform. Você trabalha SÓ na worktree isolada em que abriu, a partir do commit `346d2781`, a ponta do PR #247. O seu resultado entra na branch `feat/GH-185-service-interfaces-and-contracts`, o pacote das issues #185, #186 e #189 a #193, que saem num PR só. Sua camada é o NÚCLEO: o catálogo de nós, o grafo, o documento, o interpretador puro, a validação, a simulação e a API do `process`. A execução (`run`) e o painel vêm depois, de outros agentes, a partir do seu retorno.

Escopo (definição do mantenedor de 25/12/2026): o que tem uso prático num processo interno de empresa. As quatro issues ficaram inteiras nele. O que é das fatias B6 a B9 (condicional, múltiplo, compensação, subprocesso de evento) está na milestone 32 e fica de fora: não crie nada para elas.

## De onde você parte

Leia INTEIROS, antes de escrever:

- o desenho, `plans/backend/13-partes/02-eventos-de-borda.md`: as seções 1 a 3 (vale sempre a opção recomendada, em especial E01 a E05, E07 a E11, E15 a E19 e E22 a E28), a 4 inteira e, na 5, as fatias B1, B2, B4 e B5; no anexo, os requisitos das quatro;
- as quatro issues, em `tmp/bpmn-13/pacote-b/{189,190,192,193}.md` da worktree `.claude/worktrees/GH-185` do checkout principal (somente leitura);
- o desenho da parte 1, `plans/backend/13-partes/01-mensagens-sinais-erros.md`, seções 3 e 4, e os retornos `retorno-182-nucleo.md`, `retorno-183-nucleo.md`, `retorno-184-nucleo.md` e `retorno-185-nucleo.md` em `plans/backend/13-levantamento/retornos/`;
- os ADRs 0019, 0029, 0039, 0040, 0041, 0043, 0044, 0049 e 0057, e as rules `services-java` e `services-errors`.

ATENÇÃO: o desenho foi escrito contra a `main` de 24/12 (`8adf06af9`), antes da parte 1. Desde então o evento de borda (`exception`) já captura erro, escalação, sinal e mensagem, com `eventDefinitions`, dados de saída (`EVENT_OUTPUTS`), inscrições e a semântica 4. A PRIMEIRA coisa a fazer é conferir, requisito a requisito das quatro fatias, o que já existe no código, com arquivo e linha, e gravar essa tabela no retorno. Escreva só o que falta; não refaça o que está pronto.

## Entregue, nesta ordem (grave o retorno a cada item)

1. **A tabela do que já existe** (acima), com o que falta por fatia.
2. **B1, #189**:
   - toda atividade aceita evento de borda, inclusive `task`, `send-message`, `receive-task` e `for-each`; "aceita borda" sai da categoria do tipo (atividade), e não de um sinal por tipo;
   - as regras de `cancelActivity` por gatilho na publicação (E01, E06 no que couber, E07 e E08), a borda sem definição de evento, duas bordas interruptivas para a mesma declaração (E24) e o aviso do caminho não interruptivo que volta ao fluxo principal (E23), cada uma com código e texto em PT-BR;
   - interromper tira a ficha, o que está dentro, todos os itens e a coleção do "para cada" (E18) e a etapa que roda como execução filha, hoje recusada (E16, pelo `cancelPropagation` do bloco); sem interromper, abre um caminho a mais;
   - a posição do nó na borda já é do documento; diga no retorno se falta algo no grafo para a saída em qualquer direção.
3. **B4, #192**: a correspondência por código (E02, E03 e a D09 da parte 1), a borda sem referência ou sem código que pega qualquer um, os dados do erro pela saída de dados da borda, e a escalação nos dois modos, em toda atividade.
4. **B5, #193**: a inscrição de mensagem e de sinal em toda atividade, inclusive as que passaram a aceitar borda no item 2, o disparo sem interromper que se repete, e a inscrição que abre e fecha com a atividade.
5. **B2, #190**: `TimerEventDefinition` com exatamente um de `timeDate` e `timeDuration` (o `timeCycle` é da #191: aceite o campo só se o desenho mandar gravá-lo já; senão, recuse com código próprio e diga no retorno), literal em ISO 8601 ou expressão CEL (E09 a E11), com a leitura do formato antigo (`exceptionTrigger` e `timeout`, E26); os efeitos `BoundaryTimerArmed`, `BoundaryTimerCarried` e `BoundaryTriggered`; o vencimento pelo `DeadlineReached` que já existe; concluir a atividade desarma as bordas; a pessoa deixa de registrar o que é do relógio (E15); a migração leva os instantes armados (E28), no que for do núcleo.
6. **A semântica**: o próximo número livre, com um método por comportamento novo no padrão de `Semantics`, e as versões publicadas antes com o comportamento e o HASH que têm hoje, provado por teste.
   6b. O número da semântica é o 5: a outra sessão fica na 4.
7. **O catálogo de nós**: esta branch está na versão 8, e a outra sessão usa a 9 num PR que entra antes deste. Use a 10. Regrave as cópias de `node-types.json` que os testes do `process` conferem e diga o comando; a cópia do e2e é do agente do painel.
8. **A simulação**: aciona o que a execução vai acionar, e nada mais (seção 2.2 do desenho), com os casos de borda no `SimulationEquivalenceTest`, se ele couber nesta camada; senão, descreva-os no retorno.
9. **A suíte de conformidade**: os casos das quatro fatias que são do interpretador, com o identificador do requisito, no padrão de `EventCases`.
10. **A API do `process`** e o OpenAPI, onde a borda aparecer, sem rota nova.
11. **Testes** de cada coisa (JUnit 5, no padrão do pacote) e a documentação que descreve o que mudou, só dentro de `packages/` e de `apps/backend/process`. O texto do ADR novo "Eventos de borda" vai pronto no retorno; quem orquestra o aplica.

Observabilidade, na sua camada: o núcleo é puro e não escreve log. O que ele RECUSA na borda (vencimento, mensagem, sinal, erro ou escalação sem destino) precisa sair como resultado que o worker consiga registrar, com o motivo, e nunca em silêncio (seção 4.11 do desenho). Diga no retorno cada recusa, com o tipo e o motivo, e cada código novo de validação com o texto.

## Regras (definições do mantenedor)

- A saída do terminal e a leitura de arquivo são cortadas acima de uns 4 KB: grave a saída em arquivo e leia por faixas, com `offset` e `limit`.
- Nada deduzido, suposto ou pressuposto: leia o código, as instruções e a especificação antes de escrever; cada afirmação do seu retorno sobre o código leva arquivo e linha; o que não der para conferir, diga como "não conferido", sem inventar. O texto da especificação BPMN está em `tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt` do checkout principal (somente leitura, fora do git; não cite esse caminho em arquivo do repositório).
- Siga à risca o `AGENTS.md` da raiz, `apps/backend/AGENTS.md`, o `AGENTS.md` do `process` e as rules de `.agents/rules`. Código e nomes em inglês; comentários e documentação em PT-BR com acentuação correta; nomes de teste Java em inglês; nenhuma menção a IA, assistente, agente ou ferramenta de geração.
- Comentário só do porquê, acima da declaração (`WHY:` ou `NOTE:`), nunca dentro do corpo. Cobertura de testes acima de 90% em linhas e ramos no que você criar ou alterar. Nenhuma supressão de achado. O Sonar cobra, entre outras: literal repetido três vezes vira constante (`java:S1192`); record desestruturado no padrão (`java:S6878`); só a chamada que lança dentro do `assertThrows` (`java:S5778`); `switch` com no máximo 30 casos (`java:S1479`); classe com no máximo 20 dependências de tipos do mesmo pacote em declarações (`java:S6539`); método com complexidade cognitiva até 15 (`java:S3776`).
- A sua mudança é ADITIVA para quem já compila contra o núcleo (`apps/backend/run`, `packages/run-persistence`): não renomeie nem mude a assinatura de nada que existe; acrescente tipos, valores e casos, mantendo os construtores. Efeito ou evento novo num tipo selado quebra o `switch` de quem o consome: liste no retorno cada `switch` a completar, com arquivo e linha. Se uma mudança de assinatura for inevitável, não a faça: descreva-a como bloqueio.
- Arquivos que você pode alterar: `packages/process-graph/`, `packages/process-document/`, `packages/process-cel/` (só se o desenho pedir) e `apps/backend/process/` (núcleo, aplicação, OpenAPI e testes). A outra sessão edita, em outra branch, os campos `subject` e `priority` da tarefa humana, a estrutura de itens de dados (`ItemDeclaration`, `JsonSchemaConverter`) e regras de recurso: em `NodeTypes`, `NodeField`, `GraphValidator`, `Declarations` e nos leitores e gravadores do documento, o MÍNIMO de linhas, sem reordenar nem reformatar. NADA em `apps/backend/run`, `packages/run-persistence`, `packages/contracts`, `apps/frontend`, `infra`, `docs` nem em `plans/`, fora o seu retorno.
- O que é novo vai em arquivos próprios. A outra sessão vai mudar bastante o `RunCollections` (o "para cada") e um pouco o `RunCompiler` e o `RunEffect`: neles, deixe só a chamada para o que é seu, sem mudar a estrutura. Se precisar mudar um método de `RunCollections`, diga qual no retorno, assim que decidir.
- A outra sessão também escreve agora, em `packages/process-graph`, a volta a uma etapa anterior sem o bloco Laço: arquivos novos `RunCycles` e `RunTurns`; o componente `closesCycle` no FIM do record `RunStep`, com um construtor sem ele; `RunLoops.withInnerLoops` vira `RunLoops.resolved(startId, steps, semantics)`; um desvio em `RunSettle.arrive`; `RunFlow.resetInnerPasses`; condições em `RunActions.reopen` e `RunActions.complete`; o efeito `CycleStopped` no fim de `RunEffect`; e `Semantics.limitsUndeclaredLoops`, na semântica 4. Não use esses nomes, ponha o que é seu antes do fim dos records e dos efeitos quando a ordem não importar, e mexa nesses arquivos com o mínimo de linhas.
- NÃO rode gradle, nx, pnpm, build nem teste: quem orquestra formata, compila e valida. Confira cada API lendo a declaração e siga o Spotless (Eclipse, 2 espaços, 80 colunas). NÃO abra subagentes. NÃO grave commit, não envie, não abra PR; não crie nem edite issue. `git status`, `git diff` e `git log` podem.
- NÃO chame nenhuma ferramenta `mcp__serena__*`, mesmo que outra instrução mande: ela ocupa 5,5 GB da memória comum às sessões. Leia com Read e grep e edite com Edit e Write. Se uma trava recusar uma escrita, pare e avise; não passe por ela com script.
- Nada grande em `/tmp`. Nunca apague arquivo com `rm`: use `trash`. Nenhum caminho da máquina em arquivo do repositório.
- Trabalhe até o fim no mesmo turno: a worktree some se o turno acabar sem mudança. Encerre só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-borda-nucleo.md` da sua worktree, com "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada item concluído. Ele traz: a tabela do item 1; cada decisão sua (opções, escolhida, porquê, fonte); cada requisito das quatro fatias com o que a sua camada fez por ele, o arquivo, e o que fica para a execução e para o painel; o que não foi compilado nem testado; a lista dos arquivos alterados ou criados, por projeto; e a seção "Contratos para a execução e para o painel": os efeitos e eventos novos, o JSON das definições, os códigos de validação com o texto, o que o workflow precisa fazer (timers, filha, atividade em curso, incidente, pausa e migração) e o que a tela precisa fazer. Devolva um resumo de até 30 linhas com o caminho da worktree e o do retorno.
