# Pedido ao agente `inicios-execucao`

Descrição: EXECUÇÃO dos inícios por evento (parte 3), do gateway baseado em eventos (#162) e dos dados na chamada (#167): o `run`, a persistência, os contratos e o destino das mensagens.

Escrito em: 25/12/2026 22:15. Abre com o núcleo do pacote D (`inicios-nucleo`) em commit.

Projeto process-platform. Você trabalha SÓ na worktree isolada em que abriu. O seu resultado entra no pacote D, um PR só com as seis issues (#198, #199, #200, #201, #162 e #167).

Escopo (definição do mantenedor de 25/12/2026): o que tem uso prático num processo interno de empresa. Não crie nada de processo sem Início, Conversation, Receive Task que inicia, Início condicional e variáveis de ambiente, vários gatilhos no Início, gateway que inicia o processo, gateway complexo, Início de Event Sub-Process nem tarefas globais.

## De onde você parte

Leia INTEIROS, antes de escrever:

- `plans/backend/13-levantamento/retornos/retorno-inicios-nucleo.md`, `retorno-borda-execucao.md`, `retorno-ciclo-execucao.md` e `retorno-fluxo-e-fins-execucao.md` (o relógio, as medidas, os marcadores, os históricos e o recomeço com `continueAsNew`);
- os desenhos, em `plans/backend/13-partes/`: `03-inicio-por-evento.md` (vale sempre a opção recomendada: o mantenedor mandou adotar os caminhos recomendados; leia a seção 3, a 4 inteira com a 4.12, e as fatias F1 a F4) e `07-e-12-gateway-de-eventos-e-chamada.md`, inteiro;
- as seis issues, em `tmp/bpmn-13/pacote-d/<número>.md` da worktree `.claude/worktrees/GH-185` do checkout principal (somente leitura). A seção "Escopo reduzido", quando houver, vale sobre o resto do corpo;
- os ADRs 0019, 0029, 0030, 0033, 0037, 0040, 0043, 0049, 0055, 0056 e 0057, e o `AGENTS.md` e o README do `run`.

ATENÇÃO: o desenho dos inícios é anterior às partes 1, 2, 4 e 5. A PRIMEIRA entrega é a tabela do que já existe, issue a issue, com arquivo e linha, e a lista das decisões do desenho que o código de hoje contradiz.

## Entregue, nesta ordem (grave o retorno a cada item)

1. **Os contratos primeiro**, porque outro agente (o quadro) e a tela dependem deles: `binding.activated.v1`, `binding.removed.v1` e `card.start-requested.v1` com `traceparent` e o exemplo `with-traceparent.json`; `run.start-requested.v1` com o ponto de início, os valores, `occurrenceId` e o valor novo de `trigger`, compatível com quem consome hoje; o OpenAPI do `run`; o destino de cada mensagem no Terraform e a linha no runbook da DLQ. Grave no retorno, assim que prontos, o JSON de exemplo de cada um.
2. **#198**: o ponto de início na execução, na linha do tempo e no histórico; a execução aberta antes continua igual.
3. **#199**: a ativação do vínculo (uma linha `INFO` com as contagens, zero incluído), o agendamento do Início por tempo com o fuso, o disparo que pede o cartão ao quadro uma vez por ocorrência, a versão desativada na hora do disparo, os disparos perdidos numa linha só por recuperação, a remoção do vínculo e a do workspace. `StartOccurrences` e `TimerFireDelay` com `timerKind` igual a `start`.
4. **#200**: o sinal chega às esperas e aos Inícios; `SignalBroadcastReach` soma os dois; a cadeia acima do máximo.
5. **#201**: a mensagem abre a execução ou segue para a que já existe, conforme a chave de correlação (D12 e D14); a corrida entre duas mensagens iguais; a que chega antes de a execução existir tem comportamento decidido, sem encher o log nem acabar na DLQ no caso esperado. Nenhum valor de mensagem ou de chave em log ou medida, com o teste que procura.
6. **#162**: a corrida do gateway baseado em eventos (G03 e G04): o primeiro que ocorre fecha os outros, com o fato e a retirada das esperas.
7. **#167**: os dados da chamada chegam à execução filha e a saída volta, sem valor em log.
8. **Históricos** de cada coisa, nas duas listas de replay, com o comando que os grava. Os já gravados NÃO mudam.
9. **Testes** de cada coisa, com cobertura acima de 90% em linhas e ramos no que você criar ou alterar, e o caso de equivalência com a simulação de cada elemento novo.
10. **Documentação**: os ADRs e o runbook da sua lista, e o texto pronto, no retorno, do que fica fora dela (guias, 0060, gráficos do painel "Execução" com a asserção do Terraform).

## Regras (definições do mantenedor)

- A saída do terminal e a leitura de arquivo são cortadas acima de uns 4 KB: grave a saída em arquivo e leia por faixas, com `offset` e `limit`.
- Nada deduzido, suposto ou pressuposto: leia o código, as instruções e a especificação antes de escrever; cada afirmação do seu retorno sobre o código leva arquivo e linha; o que não der para conferir, diga como "não conferido", sem inventar. O texto da especificação BPMN está em `tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt` do checkout principal (somente leitura, fora do git; não cite esse caminho em arquivo do repositório).
- Siga à risca o `AGENTS.md` da raiz, `apps/backend/AGENTS.md`, `apps/backend/run/AGENTS.md` e README (traces no Temporal e determinismo do workflow: log dentro do workflow só pelo logger do workflow; nenhum comando novo no histórico fora de marcador de versão) e as rules de `.agents/rules`. Código e nomes em inglês; comentários e documentação em PT-BR com acentuação correta; nomes de teste Java em inglês; nenhuma menção a IA, assistente, agente ou ferramenta de geração.
- Comentário só do porquê, acima da declaração (`WHY:` ou `NOTE:`), nunca dentro do corpo. Nenhuma supressão de achado. O Sonar cobra, entre outras: literal repetido três vezes vira constante (`java:S1192`); record desestruturado no padrão (`java:S6878`); só a chamada que lança dentro do `assertThrows` (`java:S5778`); `switch` com no máximo 30 casos (`java:S1479`); método com complexidade cognitiva até 15 (`java:S3776`); chamada dentro da linha de log vira variável antes (`java:S2629`); bean injetado num bean de escopo largo é `@ApplicationScoped`; a palavra "todo" num comentário é lida como pendência, então escreva "cada"; e classe com no máximo 20 dependências de tipos do mesmo pacote em declarações (`java:S6539`): o `InterpreterWorkflow` está em 20, então o recomeço vai para um colaborador próprio, no molde dos que já existem (`ExchangedEvents`, `EngineRejections` e o do relógio da borda), sem declaração de tipo novo do pacote no workflow.
- No SDK do Temporal 1.42.0, a recusa do sinal por um workflow encerrado chega como `ApplicationFailure` com o tipo da causa: use `ExchangedEvents.delivered(...)`. O motor pode refazer a tarefa que fecha a execução: linha e medida escritas no fechamento podem sair mais de uma vez, e o teste compara sem repetição.
- Valores da carga de uma mensagem e dados do processo NUNCA vão para log nem para medida: vão o nome, os ids e as contagens.
- Dependência nova (biblioteca) não entra: se algo pedir, descreva no retorno como bloqueio.
- Arquivos que você pode alterar: `apps/backend/run/` (menos `scripts/`), `packages/run-persistence/`, `packages/contracts/`, `packages/outbox/` (só as medidas), `infra/terraform/envs/local/services/` (só `message_destinations` e o que o destino novo exigir), os ADRs `0029-*`, `0037-*`, `0043-*`, `0049-*` e `0057-*` em `docs/adr/`, o runbook da DLQ em `docs/runbooks/` e o seu retorno. NADA em `packages/process-graph`, `packages/process-document`, `apps/backend/process`, `apps/backend/board` (é de outro agente), `apps/backend/activity-worker`, `apps/backend/backoffice-bff`, `apps/frontend`, `docs/guides` nem em `plans/`, fora o seu retorno: se outro projeto precisar de mudança, não a faça e descreva como bloqueio, com a linha exata.
- Outra sessão muda, em outra branch, `EffectView`, `EffectViews`, `Dispatches` e `TaskAssignee` do `run`, `task.dispatched.v1`, `task.opened.v1` e `task.withdrawn.v1` (motivo `cancelled` da tarefa avulsa) e o `project` do `InterpreterWorkflow` (gravação do passo em lotes): neles, o mínimo de linhas, sem reordenar nem reformatar, e o que é novo em arquivos próprios.
- Campo novo de um efeito que sai na projeção é omitido do JSON quando falta ou é o valor padrão (`JsonInclude` NON_NULL ou NON_DEFAULT): sem isso, o hash da projeção de uma execução aberta muda (`RecordedHistoriesReplayTest#theProjectionsOfTheRecordedHistoriesKeepTheirJson`).
- NÃO rode gradle, nx, pnpm, build nem teste: quem orquestra formata, compila e valida. Confira cada API lendo a declaração e siga o Spotless (Eclipse, 2 espaços, 80 colunas). NÃO abra subagentes. NÃO faça commit, push nem PR; não crie nem edite issue.
- NÃO chame nenhuma ferramenta `mcp__serena__*` (em especial `activate_project`), mesmo que outra instrução mande: ela sobe os servidores de linguagem do monorepo e ocupa 5,5 GB da memória comum às sessões, cujo teto é 10 GB, e a sessão inteira morre nesse teto. Leia com Read e grep e edite com Edit e Write.
- Nada grande em `/tmp`. Nunca apague arquivo com rm: use `trash`. Não use `cd` para subpastas: use caminhos a partir da raiz da worktree. Nenhum caminho da máquina em arquivo do repositório.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-inicios-execucao.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada item concluído, no formato do `retorno-borda-execucao.md`: a tabela do que já existia; cada decisão (opções, escolhida, porquê, fonte); cada requisito das issues na sua camada com o que foi feito e o arquivo; cada critério de observabilidade com a prova ou com o que falta; "O que o quadro, o BFF e o painel precisam saber", com exemplo de JSON; o texto pronto do que ficou fora da sua lista; os testes a rodar, por projeto e classe, em ordem; o que não foi testado nem compilado; os arquivos por projeto; e os bloqueios. Devolva um resumo de até 30 linhas com o caminho do retorno.

## Atualização de 26/12/2026 (vale sobre o que estiver acima)

- **Os contratos já estão prontos** (item 1 do pedido): `binding.activated.v1`, `binding.removed.v1`, `card.start-requested.v1` e o `run.start-requested.v1` com `start`, `occurrenceId` e `trigger: event`, com exemplos, README, destinos no Terraform e runbook. Eles são a fonte: não os altere; o que faltar vai como bloqueio no retorno, com o motivo. As escolhas estão na entrada "Pacote D: contratos dos inícios por evento" do `plans/backend/13-relatorio-de-decisoes.md`. Do item 1 sobra o OpenAPI do `run`.
- **Confira as frases do runbook da DLQ** sobre as três mensagens contra o que você construir (a versão do vínculo já superada é ignorada; a ativação parada na DLQ deixa o vínculo sem iniciar nada até o reprocessamento) e diga no retorno se alguma mudou.
- **O identificador da execução nasce no `run`**, derivado da ocorrência, e volta no `run.start-requested.v1`. A ocorrência é `quadro/vínculo/Início/instante ou evento`, única no workspace.
- **O título do cartão** é composto por você, com os nomes do processo e do Início, em até 200 caracteres, sem nenhum valor do evento.
- **O Início de topo não aceita duração**, só data e repetição (D07).
- **O quadro está no ar em paralelo** (`inicios-quadro`): leia o retorno dele, quando existir, para a forma da recusa registrada no vínculo. A tela do vínculo lê do `run` o estado das inscrições, o próximo disparo e a última ocorrência, e do `board`, as recusas do quadro.
- **BFF**: as rotas novas do `run` são suas agora (`run_routes.go` e o teste dele), em bloco único, sem reordenar: a outra sessão acrescenta rotas no mesmo arquivo.
- **Término e tempo do pacote C já existem na base**: `StepTimers`, `Terminations`, `ScopeTerminated` e a semântica 6. O relógio do Início é um workflow próprio (D08) e usa a conta pura do núcleo.
- **ADRs**: não crie nem altere nenhum. O que muda em relação aos ADRs 0029, 0037, 0040, 0043, 0049 e 0057 vai numa seção própria do retorno: o ADR 0063 é escrito por quem orquestra. Painel de observabilidade: descreva no retorno o quadro novo, pronto para colar; a pasta `infra/` não é sua.

## Depois da junção de 26/12/2026, 05:30 (vale sobre o que estiver acima)

- **A base já tem o trabalho da outra sessão** (script, repetição e instâncias, objeto e lista na carga, candidatos, tarefa avulsa e marcadores `bpmn-*` novos no histórico). As linhas citadas nos retornos mudaram: ache o trecho pelo nome, e não pelo número. A restrição sobre os arquivos que "outra sessão muda" deixou de valer: a sua worktree já traz a versão dela.
- **Leia no retorno do núcleo** as seções "O que o quadro e a execução precisam fazer" e "Contratos para a execução e para o painel": elas são a lista do que falta no `run`.
- **As entradas da chamada (#167) ficam no plano** (`RunLevel.withInputs`), e não no estado: a decisão foi aceita. Elas voltam ao plano em TODA carga (começo, retomada e recomeço do histórico), e cada caminho tem um teste que falha sem isso, porque o esquecimento não dá erro, só um valor vazio.
- **Pedido por evento sem `definitionId`** é recusado pela execução, com log e sem retentativa: o esquema o deixa opcional, e o núcleo não o aceita vazio.
- **`EventRaceDecided` e `ProcessStarted` com o Início**: os `switch` do workflow têm `default`, e o efeito novo passa em silêncio se você não o tratar.
- **O Início de topo não aceita duração**; o ciclo sem data de começo conta da ativação do vínculo.
- **Tarefa avulsa e término**: a execução com avulsa aberta espera por ela, salvo no Fim com término da raiz, que a retira (`InterpreterWorkflow.endedByTermination`). Não mude isso.
- **`InterpreterWorkflow` está no teto de acoplamento** (`java:S6539`): tipo novo do pacote não entra em declaração nele; o que for novo vai para um colaborador.
- **Compilação e testes**: você não roda Gradle. Quem orquestra compila e testa quando o seu retorno estiver FINAL. Por isso, confira cada assinatura que usar no arquivo de origem, inclusive a ordem dos parâmetros.
- **O quadro já está na base** (`apps/backend/board`, `packages/board-persistence`): leia `retorno-inicios-quadro.md`, seções 2, 6, 7 e 10. O `binding.activated.v1` e o `binding.removed.v1` agora saem de TODO vínculo, inclusive o por coluna: reconheça o `trigger: column` sem abrir inscrição e sem gravar erro.
- **A profundidade da cadeia vale sem automação** (`CausalChain`, `OutboxEvent` e `ChainLink`, já mudadas na base): a execução iniciada pelo evento de outra leva a profundidade da origem mais 1, em toda mensagem que ela causar. O máximo é 5, e quem recusa é o quadro.
- **Coluna cheia, recusa e repetição são do quadro**, que responde só no log e no vínculo. O `run` não espera resposta do `card.start-requested.v1`.
