# Pedido ao agente `ciclo-nucleo`

Descrição: núcleo do temporizador de borda cíclico (fatia B3 da parte 2 da entrega 13), issue #191.

Escrito em: 25/12/2026 19:35. Abre quando o núcleo da borda estiver com commit na branch do pacote.

Projeto process-platform. Você trabalha SÓ na worktree isolada em que abriu. O seu resultado entra na branch `feat/GH-185-service-interfaces-and-contracts`. Sua camada é o NÚCLEO: o grafo, o documento, o interpretador puro, a validação, a simulação e a API do `process`. A execução (`run`), com o recomeço do histórico (`continueAsNew`), e o painel são de outros agentes, a partir do seu retorno.

## De onde você parte

Leia INTEIROS, antes de escrever:

- o retorno do núcleo da borda, `plans/backend/13-levantamento/retornos/retorno-borda-nucleo.md`: `TimerEventDefinition`, `RunClocks`, `RunTimer`, os efeitos `BoundaryTimerArmed`, `BoundaryTimerCarried` e `BoundaryTriggered`, e `RunState.boundaryTimers()`;
- o desenho, `plans/backend/13-partes/02-eventos-de-borda.md`: E09 a E13, E18 e E25 (vale sempre a opção recomendada; na E13, a opção A foi adotada), a seção 4 e a fatia B3; no anexo, o requisito 10:10-235 e o caso 11:11-106;
- os desenhos que usam o mesmo cálculo: `03-inicio-por-evento.md`, a decisão D07 e a fatia F2 (início por tempo), e `04-eventos-intermediarios.md`, a fatia I4 (temporizador do fluxo). O `TimerCycle` é UM só para os três: escreva a API pensando neles e diga no retorno como cada um o usa;
- a issue, em `tmp/bpmn-13/pacote-b/191.md` da worktree `.claude/worktrees/GH-185` do checkout principal (somente leitura);
- os ADRs 0019, 0029, 0039, 0041 e 0049 e as rules `services-java` e `services-errors`.

## Entregue, nesta ordem (grave o retorno a cada item)

1. **`TimerCycle`**: o ciclo do ISO 8601 (`R/PT1H`, `R5/P1D`, com início e com fim opcionais), puro, sem relógio próprio: dado o começo e a ocorrência anterior, dá a próxima ou diz que acabou. Meses e anos no calendário do fuso da definição e, sem ele, em UTC. O repositório já calcula calendário ou recorrência em algum lugar? Procure antes de escrever (rule de reuso) e use só o `java.time`. Biblioteca nova não entra.
2. **`timeCycle` na `TimerEventDefinition`**: exatamente um dos três campos, literal ou expressão, no grafo e na ida e volta do documento.
3. **Validação**: formato, intervalo mínimo de 1 minuto, zero repetições, e o aviso de que numa borda que interrompe só a primeira ocorrência vale (E12), cada um com código e texto em PT-BR.
4. **Interpretador**: a borda sem interromper arma de novo depois de cada disparo, até o número de repetições ou até a atividade sair; a que interrompe dispara só uma vez. O número da ocorrência vai no efeito do disparo e no relógio armado, para o fato e a tela. O atraso não acumula: a ocorrência seguinte conta do instante previsto, e não do instante em que o disparo foi aplicado. Diga o que acontece quando o worker ficou parado por várias ocorrências (opções, escolhida e porquê: uma só atrasada ou todas).
5. **Estado levado pelo recomeço do histórico**: confira que `RunState` leva tudo o que o ciclo precisa (repetição atual, vencimento), com ida e volta pelo JSON provada por teste, e que a entrada de retomada (`ResumeEntry.boundaryDues`) aceita a borda cíclica no meio do ciclo.
6. **Simulação**: a pessoa faz o tempo passar uma ocorrência por vez, e a resposta diz o número dela.
7. **API do `process`**: OpenAPI e códigos novos.
8. **Casos de conformidade** sob 11:11-106, com títulos próprios, e testes de cada coisa, com cobertura acima de 90% em linhas e ramos.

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

Grave em `plans/backend/13-levantamento/retornos/retorno-ciclo-nucleo.md` da sua worktree, com "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada item concluído. Ele traz: cada decisão sua (opções, escolhida, porquê, fonte); o requisito 10:10-235 e o caso 11:11-106 com o que a sua camada fez por eles, o arquivo, e o que fica para a execução e para o painel; o que não foi compilado nem testado; a lista dos arquivos alterados ou criados, por projeto; e a seção "Contratos para a execução e para o painel": os efeitos e eventos novos, o JSON das definições, os códigos de validação com o texto, o que o workflow precisa fazer (o relógio que rearma, o recomeço do histórico, incidente, pausa e migração) e o que a tela precisa fazer. Devolva um resumo de até 30 linhas com o caminho da worktree e o do retorno.
