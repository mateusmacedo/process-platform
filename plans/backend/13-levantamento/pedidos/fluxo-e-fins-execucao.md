# Pedido ao agente `fluxo-e-fins-execucao`

Descrição: EXECUÇÃO dos eventos intermediários (parte 4) e dos eventos de fim (parte 5) da entrega 13: o worker do Temporal, a projeção, os contratos, a API do `run` e o motivo novo no `task`.

Escrito em: 25/12/2026 22:13. Abre com o núcleo do pacote C (`fluxo-e-fins-nucleo`) em commit.

Projeto process-platform. Você trabalha SÓ na worktree isolada em que abriu. O seu resultado entra no pacote C, um PR só com as dez issues (#208, #209, #210, #211, #215, #216, #217, #218, #220 e #221).

Escopo (definição do mantenedor de 25/12/2026): o que tem uso prático num processo interno de empresa. Não crie nada de captura condicional (I5), Link (I6), vários gatilhos (I7 e T4), Cancel, compensação e Transaction (T7) nem coreografia (T8).

## De onde você parte

Leia INTEIROS, antes de escrever:

- `plans/backend/13-levantamento/retornos/retorno-fluxo-e-fins-nucleo.md` (o que o núcleo entrega, os efeitos novos e a lista dos `switch` a completar), `retorno-borda-execucao.md` e `retorno-ciclo-execucao.md` (o relógio, `TimerFireDelay`, os marcadores, os históricos e o recomeço com `continueAsNew`: todo estado novo do workflow precisa atravessar o recomeço);
- os desenhos: `plans/backend/13-partes/04-eventos-intermediarios.md` (4.5 a 4.8, 4.11 e, na 5, as linhas de worker, serviços e contratos das fatias I1, I2, I3, I4 e I8) e `plans/backend/13-partes/05-eventos-de-fim.md` (D02 a D07, D14, as seções equivalentes e as fatias T1, T2, T3, T5 e T6). Vale sempre a opção recomendada;
- as dez issues, em `tmp/bpmn-13/pacote-c/<número>.md` da worktree `.claude/worktrees/GH-185` do checkout principal (somente leitura). A #215 tem "Escopo reduzido", que vale sobre o resto do corpo dela;
- os ADRs 0029, 0041, 0043, 0044, 0049, 0056, 0057 e 0060, e o `AGENTS.md` e o README do `run` e do `task`.

A PRIMEIRA entrega é a tabela do que já existe, issue a issue, com arquivo e linha: a parte 1 já fez mensagem, sinal, erro e escalação no fluxo e no fim. O que está pronto não se reescreve; diga o teste que prova e acrescente só o que faltar.

## O que mudou depois que o pedido foi escrito (26/12/2026, 01:25)

- O núcleo está em commit na sua base, com 2.996 testes sem falha. A seção "Contratos para a execução e para o painel" do retorno dele diz, com arquivo e linha, o que o workflow precisa fazer: é o seu ponto de partida.
- O catálogo de nós é o **12**, e não o 11 (o 11 fica com a outra sessão). A semântica é a 6. Os dois roteiros `smoke-*.sh` do `run` já esperam a 6: não os altere.
- **Fim implícito (#220)**: os requisitos 10:10-148 e 10:10-149 não são construídos. Não troque o desfecho "Caminho sem continuação" (o item 6 fica sem essa parte): diga no retorno o que o nível em que uma etapa não tem saída mostra hoje.
- **Tempo que não se calcula no meio do fluxo**: a etapa abre para uma pessoa (`waiting` igual a `PERSON`, aviso `timer-not-evaluated`). O `run` abre a tarefa, grava o fato e escreve `WARN` com o bloco e o motivo, sem o valor da expressão.
- **Término na raiz**: as etapas interrompidas não podem aparecer como concluídas, e a atividade automática em curso é cancelada. É o ponto que o núcleo deixou explícito para você.
- Os achados do Sonar no PR anterior, para não repetir: ternário dentro de ternário (`java:S3358`), caso vazio de `switch` (`java:S108`), variável local com o nome de um campo (`java:S1117`), campo privado que só um método usa (`java:S1450`), conversão de tipo sem uso (`java:S1905`) e, no `switch` de efeito ou de fato, o padrão que abre o registro sempre que todos os componentes são usados (`java:S6878`).

## Entregue, nesta ordem (grave o retorno a cada item)

1. **#208**: o marco sem gatilho grava o mesmo fato e conta na mesma medida de hoje; a passagem pelo lançamento sem marco aparece na execução. A fonte dela está em aberto no desenho (ponto 1 dos "Pontos em aberto de observabilidade" da 4.11): veja no código de onde o diagrama da execução tira hoje os nós já percorridos que não são etapa (gateway, por exemplo), siga o mesmo caminho e registre a decisão com as opções; a escalação lançada no fluxo com o nome do evento.
2. **#209 e #210**: prova de que a captura e o lançamento no fluxo contam em `MessageDeliveries` e `SignalBroadcastReach` (zero incluído) e gravam um fato por passagem dentro de um laço, sem os valores da carga em log.
3. **#211**: a captura de tempo no fluxo com data, duração e ciclo (uma vez, na próxima ocorrência): `TimerFireDelay` com `timerKind` igual a `intermediate`, também para o bloco `timer` antigo; `INFO` da data já passada e do ciclo sem ocorrência futura; `run.timer-started.v1` com o vencimento calculado.
4. **#216**: o término. Cancela as atividades em curso (`WARN` com o efeito possível), retira as tarefas com o motivo `terminated` (esquema, `task` e exemplos), encerra a execução filha pela escolha do bloco, não compensa; o fato com o Fim, o nível e as contagens; `ScopeTerminated` com `level` igual a `process` ou `subprocess`; o término repetido e o retido na pausa escrevem `INFO`; como a execução terminada aparece em `run.closed.v1` e em quem consome (`board`, `integration`): se algum consumidor recusar o valor novo, diga qual e com a linha.
5. **#217 e #218**: os fins com dados, de erro, de escalação e de sinal: o fato com o nome do Fim, as medidas e o incidente do erro sem captura, no que faltar.
6. **#220 e #221**: o desfecho "Concluído" do nível sem Fim em `run.closed.v1`; a escolha sem saída separada dele; o término num subprocesso de várias instâncias diz qual instância terminou.
7. **Históricos** `intermediate-messages.json`, `intermediate-timers.json`, `terminate.json` e `end-results.json`, nas duas listas de replay, com o comando que os grava. Os já gravados NÃO mudam: marcador novo só é consultado quando o desenho tem o elemento novo.
8. **Total de ocorrências**: troque a busca de `BoundaryCycle` (`run-core`) pelo `total()` do `TimerCycle`, se o núcleo o entregou.
9. **Documentação**: os ADRs da sua lista, e o texto pronto, no retorno, do que fica fora dela (0039, 0060, guias, gráficos do painel "Execução" com a asserção do Terraform).
10. **Testes** de cada coisa, com cobertura acima de 90% em linhas e ramos no que você criar ou alterar, e o caso de equivalência com a simulação (`SimulationEquivalenceTest`) de cada elemento novo.

## Regras (definições do mantenedor)

- A saída do terminal e a leitura de arquivo são cortadas acima de uns 4 KB: grave a saída em arquivo e leia por faixas, com `offset` e `limit`.
- Nada deduzido, suposto ou pressuposto: leia o código, as instruções e a especificação antes de escrever; cada afirmação do seu retorno sobre o código leva arquivo e linha; o que não der para conferir, diga como "não conferido", sem inventar. O texto da especificação BPMN está em `tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt` do checkout principal (somente leitura, fora do git; não cite esse caminho em arquivo do repositório).
- Siga à risca o `AGENTS.md` da raiz, `apps/backend/AGENTS.md`, `apps/backend/run/AGENTS.md` e README (traces no Temporal e determinismo do workflow: log dentro do workflow só pelo logger do workflow; nenhum comando novo no histórico fora de marcador de versão) e as rules de `.agents/rules`. Código e nomes em inglês; comentários e documentação em PT-BR com acentuação correta; nomes de teste Java em inglês; nenhuma menção a IA, assistente, agente ou ferramenta de geração.
- Comentário só do porquê, acima da declaração (`WHY:` ou `NOTE:`), nunca dentro do corpo. Nenhuma supressão de achado. O Sonar cobra, entre outras: literal repetido três vezes vira constante (`java:S1192`); record desestruturado no padrão (`java:S6878`); só a chamada que lança dentro do `assertThrows` (`java:S5778`); `switch` com no máximo 30 casos (`java:S1479`); método com complexidade cognitiva até 15 (`java:S3776`); chamada dentro da linha de log vira variável antes (`java:S2629`); bean injetado num bean de escopo largo é `@ApplicationScoped`; a palavra "todo" num comentário é lida como pendência, então escreva "cada"; e classe com no máximo 20 dependências de tipos do mesmo pacote em declarações (`java:S6539`): o `InterpreterWorkflow` está em 20, então o recomeço vai para um colaborador próprio, no molde dos que já existem (`ExchangedEvents`, `EngineRejections` e o do relógio da borda), sem declaração de tipo novo do pacote no workflow.
- No SDK do Temporal 1.42.0, a recusa do sinal por um workflow encerrado chega como `ApplicationFailure` com o tipo da causa: use `ExchangedEvents.delivered(...)`. O motor pode refazer a tarefa que fecha a execução: linha e medida escritas no fechamento podem sair mais de uma vez, e o teste compara sem repetição.
- Valores da carga de uma mensagem e dados do processo NUNCA vão para log nem para medida: vão o nome, os ids e as contagens.
- Dependência nova (biblioteca) não entra: se algo pedir, descreva no retorno como bloqueio.
- Arquivos que você pode alterar: `apps/backend/run/` (menos `scripts/`), `apps/backend/task/` (só para aceitar o motivo `terminated` da retirada), `apps/backend/integration/` (só se um desfecho novo passar pelo webhook), `packages/run-persistence/`, `packages/contracts/`, `packages/outbox/` (só as medidas), os ADRs `0029-*`, `0043-*`, `0049-*` e `0057-*` em `docs/adr/` e o seu retorno. NADA em `packages/process-graph`, `packages/process-document`, `apps/backend/process`, `apps/backend/activity-worker`, `apps/backend/backoffice-bff`, `apps/frontend`, `infra`, `docs/guides` nem em `plans/`, fora o seu retorno: se o núcleo precisar de mudança, não a faça e descreva como bloqueio, com a linha exata.
- Outra sessão muda, em outra branch, `EffectView`, `EffectViews`, `Dispatches` e `TaskAssignee` do `run`, `task.dispatched.v1`, `task.opened.v1` e `task.withdrawn.v1` (motivo `cancelled` da tarefa avulsa) e o `project` do `InterpreterWorkflow` (gravação do passo em lotes): neles, o mínimo de linhas, sem reordenar nem reformatar, e o que é novo em arquivos próprios.
- Campo novo de um efeito que sai na projeção é omitido do JSON quando falta ou é o valor padrão (`JsonInclude` NON_NULL ou NON_DEFAULT): sem isso, o hash da projeção de uma execução aberta muda (`RecordedHistoriesReplayTest#theProjectionsOfTheRecordedHistoriesKeepTheirJson`).
- NÃO rode gradle, nx, pnpm, build nem teste: quem orquestra formata, compila e valida. Confira cada API lendo a declaração e siga o Spotless (Eclipse, 2 espaços, 80 colunas). NÃO abra subagentes. NÃO faça commit, push nem PR; não crie nem edite issue.
- NÃO chame nenhuma ferramenta `mcp__serena__*` (em especial `activate_project`), mesmo que outra instrução mande: ela sobe os servidores de linguagem do monorepo e ocupa 5,5 GB da memória comum às sessões, cujo teto é 10 GB, e a sessão inteira morre nesse teto. Leia com Read e grep e edite com Edit e Write.
- Nada grande em `/tmp`. Nunca apague arquivo com rm: use `trash`. Não use `cd` para subpastas: use caminhos a partir da raiz da worktree. Nenhum caminho da máquina em arquivo do repositório.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-fluxo-e-fins-execucao.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada item concluído, no formato do `retorno-borda-execucao.md`: a tabela do que já existia; cada decisão (opções, escolhida, porquê, fonte); cada requisito das dez issues na sua camada com o que foi feito e o arquivo; cada critério de observabilidade com a prova ou com o que falta; "O que o painel e o BFF precisam saber", com exemplo de JSON e o que fica errado na tela até ela mudar; o texto pronto do que ficou fora da sua lista; os testes a rodar, por projeto e classe, em ordem; o que não foi testado nem compilado; os arquivos por projeto; e os bloqueios. Devolva um resumo de até 30 linhas com o caminho do retorno.
