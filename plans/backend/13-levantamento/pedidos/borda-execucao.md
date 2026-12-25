# Pedido ao agente `borda-execucao`

Descrição: execução dos eventos de borda (fatias B1, B4, B5 e B2 da parte 2 da entrega 13), issues #189, #192, #193 e #190.

Escrito em: 25/12/2026 19:19. Abre quando o núcleo da borda estiver com commit na branch do pacote.

Projeto process-platform. Você trabalha SÓ na worktree isolada em que abriu. O seu resultado entra na branch `feat/GH-185-service-interfaces-and-contracts`, o pacote das issues #185, #186 e #189 a #193, que saem num PR só. Sua camada é a EXECUÇÃO: o serviço que roda os processos (`run`: núcleo, API e workers), a persistência dele, os contratos que mudam e a observabilidade disso. O painel vem depois, de outro agente, a partir do seu retorno.

Escopo (definição do mantenedor de 25/12/2026): o que tem uso prático num processo interno de empresa. As quatro issues ficaram inteiras nele. Das fatias B6 a B9 (condicional, múltiplo, compensação, subprocesso de evento) não crie nada. A B3 (ciclos, #191) vem logo depois, noutro agente: não a escreva, mas não deixe nada que a impeça.

## De onde você parte

Leia INTEIROS, antes de escrever:

- o retorno do núcleo, `plans/backend/13-levantamento/retornos/retorno-borda-nucleo.md`, em especial "Contratos para a execução e para o painel" e "O que o workflow (`run-worker`) precisa fazer": a tabela dos lugares que faltam e as oito regras são o seu roteiro;
- o desenho, `plans/backend/13-partes/02-eventos-de-borda.md`: E04, E09, E11, E15 a E18, E22, E25 e E28 da seção 3 (vale sempre a opção recomendada), a seção 4 (4.5 a 4.8 e 4.11, com os dois critérios de aceite de observabilidade) e, na 5, as fatias B1, B2, B4 e B5; no anexo, os requisitos das quatro;
- as quatro issues, em `tmp/bpmn-13/pacote-b/{189,190,192,193}.md` da worktree `.claude/worktrees/GH-185` do checkout principal (somente leitura);
- os retornos `retorno-182-execucao.md`, `retorno-183-execucao.md`, `retorno-184-execucao.md` e `retorno-lacunas-java.md`, em `plans/backend/13-levantamento/retornos/`: a espera por mensagem, a inscrição, a linha por mensagem e o `CorrelatedInput`;
- os ADRs 0019, 0029, 0039, 0040, 0041, 0043, 0044, 0049, 0055, 0056 e 0057 e as rules `services-java` e `services-errors`.

ATENÇÃO: o desenho foi escrito contra a `main` de 24/12, antes da parte 1. A PRIMEIRA coisa a fazer é conferir, requisito a requisito da sua camada, o que já existe no código, com arquivo e linha, e gravar essa tabela no retorno. Escreva só o que falta.

## Entregue, nesta ordem (grave o retorno a cada item)

1. **A tabela do que já existe** (acima), com o que falta por fatia.
2. **O relógio da borda no workflow (B2)**:
   - `BoundaryTimerArmed` calcula o vencimento uma vez e o guarda por ficha e borda; `BoundaryTimerCarried` troca a ficha sem mudar o vencimento; o que não está mais em `RunState.boundaryTimers()` sai do mapa depois de cada passo aceito;
   - o vencimento mais próximo soma os da borda, e volta como `DeadlineReached(step, token, exception)`; dois vencimentos no mesmo instante seguem uma ordem fixa, escrita e testada;
   - o relógio corre durante a pausa, e o que ele abre fica no portão (E09); sobrevive ao incidente que reabre a etapa e à reatribuição da tarefa;
   - a data que já passou ao armar vence na hora (E11);
   - a migração leva os vencimentos: `ResumeEntry.boundaryDues` preenchido por `RunMigrationAnalyzer`, com o vencimento de cada borda gravado na ativação (E28).
3. **O disparo (`BoundaryTriggered`)**: a visão, o fato `run.boundary-triggered.v1` na linha do tempo, no registro de mudanças e na caixa de saída, com a borda, o gatilho, se interrompeu, o instante previsto e quantos itens foram cancelados; o esquema em `packages/contracts`, com exemplo, no molde de um `run.*` que já existe.
4. **A interrupção (B1)**: a etapa que a borda retira sai como interrompida, em toda atividade; a atividade automática em curso recebe o cancelamento (E17); a execução filha segue o `cancelPropagation` do bloco (E16); o incidente aberto na etapa é encerrado como etapa que saiu por outro caminho; a tarefa de pessoa é retirada por `task.withdrawn.v1`, como hoje. Confira no `activity-worker` se a atividade honra o cancelamento e diga no retorno o que achou, sem alterar aquele projeto.
5. **Erro, escalação, mensagem e sinal em toda atividade (B4 e B5)**: as atividades que passaram a aceitar borda no núcleo (tarefa simples, envio, recebimento e "para cada") recebem as inscrições de mensagem e de sinal, que abrem e fecham com a atividade; o disparo sem interromper se repete e cada um registra o seu fato.
6. **Leitura da execução e da tarefa**: a ativação traz as bordas armadas (id, nome, gatilho, se interrompe, vencimento) no OpenAPI do `run`; `task.dispatched.v1` leva à tarefa só as exceções que a pessoa pode registrar. Na semântica 5 são a borda de erro e a de escalação, com ou sem definição (E15, decidida em 25/12 19:28); sinal, mensagem e tempo ficam de fora. O núcleo dessa parte está sendo escrito por outro agente (`RunOpenStep`, filtro `raisable`): leia as exceções da etapa aberta como hoje, sem regra própria no `run`, e o justificado pela pessoa segue como já segue.
7. **Versões publicadas e históricos**: cada mudança de comando do histórico entra atrás de `Workflow.getVersion`, no padrão de `InterpreterWorkflow`; os históricos gravados continuam passando; dois históricos novos nas duas listas de replay, `boundaries.json` (interrupção em cada tipo de atividade) e `boundary-timers.json`. Quem orquestra grava os históricos: deixe o teste que os grava no molde do que gravou `correlation-context.json` e diga o comando.
8. **Equivalência com a simulação**: `SimulationEquivalenceTest` ganha os casos de borda, inclusive o de tempo.
9. **Observabilidade** (seção 4.11 do desenho e os critérios de aceite de B1 e B2):
   - `WARN` da borda que interrompe atividade automática em curso, com execução, etapa, ativação, borda e atividade, dizendo que o efeito externo pode ter ocorrido, e a mesma informação na linha do tempo;
   - `INFO` do vencimento que chega depois de a atividade sair e da data já passada ao armar;
   - as medidas `BoundaryTriggered` (por gatilho e se interrompeu) e `TimerFireDelay` (o atraso entre o previsto e o disparo), em `MetricLines` ou no par dele na persistência, no padrão das que já existem;
   - cada linha e cada medida com teste. O gráfico no painel "Execução" e a linha do guia ficam descritos no retorno, com o texto pronto.
10. **Documentação** do que mudou, no lugar: README do `run` e do worker, e os ADRs 0029, 0041, 0043 e 0049 no que a borda por relógio altera.
11. **Testes** de cada coisa, com cobertura acima de 90% em linhas e ramos.

## Regras (definições do mantenedor)

- A saída do terminal e a leitura de arquivo são cortadas acima de uns 4 KB: grave a saída em arquivo e leia por faixas, com `offset` e `limit`.
- Nada deduzido, suposto ou pressuposto: leia o código, as instruções e a especificação antes de escrever; cada afirmação do seu retorno sobre o código leva arquivo e linha; o que não der para conferir, diga como "não conferido", sem inventar. O texto da especificação BPMN está em `tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt` do checkout principal (somente leitura, fora do git; não cite esse caminho em arquivo do repositório).
- Siga à risca o `AGENTS.md` da raiz, `apps/backend/AGENTS.md`, `apps/backend/run/AGENTS.md` e README (traces no Temporal e determinismo do workflow: log dentro do workflow só pelo logger do workflow; nenhum comando novo no histórico fora de marcador de versão) e as rules de `.agents/rules`. Código e nomes em inglês; comentários e documentação em PT-BR com acentuação correta; nomes de teste Java em inglês; nenhuma menção a IA, assistente, agente ou ferramenta de geração.
- Comentário só do porquê, acima da declaração (`WHY:` ou `NOTE:`), nunca dentro do corpo. Nenhuma supressão de achado. O Sonar cobra, entre outras: literal repetido três vezes vira constante (`java:S1192`); record desestruturado no padrão (`java:S6878`); só a chamada que lança dentro do `assertThrows` (`java:S5778`); `switch` com no máximo 30 casos (`java:S1479`); método com complexidade cognitiva até 15 (`java:S3776`); chamada dentro da linha de log vira variável antes (`java:S2629`); bean injetado num bean de escopo largo é `@ApplicationScoped`; a palavra "todo" num comentário é lida como pendência, então escreva "cada"; e classe com no máximo 20 dependências de tipos do mesmo pacote em declarações (`java:S6539`): o `InterpreterWorkflow` está em 20, então o relógio e o disparo da borda vão para um colaborador próprio, no molde de `ExchangedEvents` e `EngineRejections`, sem declaração de tipo novo do pacote no workflow.
- No SDK do Temporal 1.42.0, a recusa do sinal por um workflow encerrado chega como `ApplicationFailure` com o tipo da causa: use `ExchangedEvents.delivered(...)`. O motor pode refazer a tarefa que fecha a execução: linha e medida escritas no fechamento podem sair mais de uma vez, e o teste compara sem repetição.
- Valores da carga de uma mensagem e dados do processo NUNCA vão para log nem para medida: vão o nome, os ids e as contagens.
- Dependência nova (biblioteca) não entra: se algo pedir, descreva no retorno como bloqueio.
- Arquivos que você pode alterar: `apps/backend/run/` (menos `scripts/`), `packages/run-persistence/`, `packages/contracts/`, `packages/outbox/` (só se uma medida pedir), os ADRs `0029-*`, `0041-*`, `0043-*` e `0049-*` em `docs/adr/` e o seu retorno. NADA em `packages/process-graph`, `packages/process-document`, `apps/backend/process`, `apps/backend/activity-worker`, `apps/backend/task`, `apps/backend/backoffice-bff`, `apps/frontend`, `infra`, `docs/guides` nem em `plans/`, fora o seu retorno: se o núcleo precisar de mudança, não a faça e descreva como bloqueio, com a linha exata.
- Outra sessão muda agora, em outra branch, `EffectView`, `EffectViews`, `Dispatches` e `TaskAssignee` do `run` (candidatos da tarefa) e `task.dispatched.v1` e `task.opened.v1`: neles, o mínimo de linhas, sem reordenar nem reformatar, e o que é novo em arquivos próprios.
- NÃO rode gradle, nx, pnpm, build nem teste: quem orquestra formata, compila e valida. Confira cada API lendo a declaração e siga o Spotless (Eclipse, 2 espaços, 80 colunas). NÃO abra subagentes. NÃO faça commit, push nem PR; não crie nem edite issue.
- NÃO chame nenhuma ferramenta `mcp__serena__*` (em especial `activate_project`), mesmo que outra instrução mande: ela sobe os servidores de linguagem do monorepo e ocupa 5,5 GB da memória comum às sessões, cujo teto é 10 GB, e a sessão inteira morre nesse teto. Leia com Read e grep e edite com Edit e Write.
- Nada grande em `/tmp`. Nunca apague arquivo com rm: use `trash`. Não use `cd` para subpastas: use caminhos a partir da raiz da worktree. Nenhum caminho da máquina em arquivo do repositório.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-borda-execucao.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada item concluído. O retorno traz: a tabela do que já existia; cada decisão sua (opções, escolhida, porquê, fonte); cada requisito das quatro fatias na sua camada com o que foi feito e o arquivo; cada item dos critérios de aceite de observabilidade com a prova ou com o que falta; as linhas de log, os fatos e as medidas novas; o que mudou em histórico gravado; "O que o painel e o BFF precisam saber" (campos novos da leitura, com exemplo de JSON); o texto pronto do que ficou fora da sua lista (guia, gráfico); os testes a rodar, por projeto e classe, em ordem; o que não foi testado nem compilado; a lista dos arquivos alterados ou criados, por projeto; e os bloqueios. Devolva um resumo de até 30 linhas com o caminho do retorno.
