# Pedido ao agente `inicios-quadro`

Descrição: QUADRO e BFF dos inícios por evento (parte 3): o vínculo que ativa o processo, o cartão de cada ocorrência e as rotas do painel.

Escrito em: 25/12/2026 22:15. Abre junto da execução do pacote D, assim que os contratos dela estiverem gravados no retorno.

Projeto process-platform. Você trabalha SÓ na worktree isolada em que abriu. O seu resultado entra no pacote D, um PR só com as seis issues (#198, #199, #200, #201, #162 e #167).

Escopo (definição do mantenedor de 25/12/2026): o que tem uso prático num processo interno de empresa. Não crie nada de processo sem Início, Conversation, Receive Task que inicia, Início condicional e variáveis de ambiente, vários gatilhos no Início, gateway que inicia o processo, gateway complexo, Início de Event Sub-Process nem tarefas globais.

## De onde você parte

Leia INTEIROS, antes de escrever:

- `plans/backend/13-levantamento/retornos/retorno-inicios-nucleo.md` e, na worktree do agente `inicios-execucao`, o retorno dele e os esquemas novos de `packages/contracts` (somente leitura);
- os desenhos, em `plans/backend/13-partes/`: `03-inicio-por-evento.md` (vale sempre a opção recomendada: o mantenedor mandou adotar os caminhos recomendados; leia a seção 3, a 4 inteira com a 4.12, e as fatias F1 a F4) e `07-e-12-gateway-de-eventos-e-chamada.md`, inteiro;
- as seis issues, em `tmp/bpmn-13/pacote-d/<número>.md` da worktree `.claude/worktrees/GH-185` do checkout principal (somente leitura). A seção "Escopo reduzido", quando houver, vale sobre o resto do corpo;
- os ADRs 0019, 0030, 0037, 0040, 0049 e 0055, o `AGENTS.md` e o README do `board` e o do `backoffice-bff`.

A PRIMEIRA entrega é a tabela do que já existe no vínculo do quadro com o processo, com arquivo e linha.

## Entregue, nesta ordem (grave o retorno a cada item)

1. **#198 no vínculo**: o vínculo de coluna ou manual usa o Início sem gatilho; com mais de um, a pessoa escolhe e o vínculo guarda; a recusa com código e texto.
2. **#199 a #201 no vínculo**: o vínculo por evento, com a versão que recebe o gatilho (D04), a coluna do cartão, a unicidade e a recusa do nome de mensagem em uso (D12) dizendo qual vínculo o usa; os eventos `binding.activated.v1` e `binding.removed.v1` pela outbox.
3. **O comando `card.start-requested.v1`**: cria o cartão da ocorrência uma vez só (repetição reconhecida), respeita a capacidade da coluna (D23) e pede a execução com o ponto de início, os valores e a ocorrência. `Inbox message handled` com o resultado certo em cada caso (criado, repetido, à espera de vaga, recusado).
4. **OpenAPI, README e BFF**: as rotas novas do `board` e do `run`, com o teste do BFF.
5. **Testes** de cada coisa, com cobertura acima de 90% em linhas e ramos.

## Regras (definições do mantenedor)

- A saída do terminal e a leitura de arquivo são cortadas acima de uns 4 KB: grave a saída em arquivo e leia por faixas, com `offset` e `limit`.
- Nada deduzido, suposto ou pressuposto: leia o código, as instruções e a especificação antes de escrever; cada afirmação do seu retorno sobre o código leva arquivo e linha; o que não der para conferir, diga como "não conferido", sem inventar. O texto da especificação BPMN está em `tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt` do checkout principal (somente leitura, fora do git; não cite esse caminho em arquivo do repositório).
- Siga à risca o `AGENTS.md` da raiz, `apps/backend/AGENTS.md`, `apps/backend/run/AGENTS.md` e README (traces no Temporal e determinismo do workflow: log dentro do workflow só pelo logger do workflow; nenhum comando novo no histórico fora de marcador de versão) e as rules de `.agents/rules`. Código e nomes em inglês; comentários e documentação em PT-BR com acentuação correta; nomes de teste Java em inglês; nenhuma menção a IA, assistente, agente ou ferramenta de geração.
- Comentário só do porquê, acima da declaração (`WHY:` ou `NOTE:`), nunca dentro do corpo. Nenhuma supressão de achado. O Sonar cobra, entre outras: literal repetido três vezes vira constante (`java:S1192`); record desestruturado no padrão (`java:S6878`); só a chamada que lança dentro do `assertThrows` (`java:S5778`); `switch` com no máximo 30 casos (`java:S1479`); método com complexidade cognitiva até 15 (`java:S3776`); chamada dentro da linha de log vira variável antes (`java:S2629`); bean injetado num bean de escopo largo é `@ApplicationScoped`; a palavra "todo" num comentário é lida como pendência, então escreva "cada"; e classe com no máximo 20 dependências de tipos do mesmo pacote em declarações (`java:S6539`): o `InterpreterWorkflow` está em 20, então o recomeço vai para um colaborador próprio, no molde dos que já existem (`ExchangedEvents`, `EngineRejections` e o do relógio da borda), sem declaração de tipo novo do pacote no workflow.
- No SDK do Temporal 1.42.0, a recusa do sinal por um workflow encerrado chega como `ApplicationFailure` com o tipo da causa: use `ExchangedEvents.delivered(...)`. O motor pode refazer a tarefa que fecha a execução: linha e medida escritas no fechamento podem sair mais de uma vez, e o teste compara sem repetição.
- Valores da carga de uma mensagem e dados do processo NUNCA vão para log nem para medida: vão o nome, os ids e as contagens.
- Dependência nova (biblioteca) não entra: se algo pedir, descreva no retorno como bloqueio.
- Arquivos que você pode alterar: `apps/backend/board/` (menos `scripts/`), `apps/backend/backoffice-bff/` (só `run_routes.go`, `board_routes.go` e os testes deles, com acréscimo em bloco único: a outra sessão também acrescenta rotas ali), os ADRs `0019-*`, `0030-*` e `0040-*` em `docs/adr/` e o seu retorno. NADA em `apps/backend/run`, `packages/` (o contrato é do agente `inicios-execucao`: leia na worktree dele), `apps/backend/process`, `apps/frontend`, `infra`, `docs/guides` nem em `plans/`, fora o seu retorno: se outro projeto precisar de mudança, descreva como bloqueio, com a linha exata.
- Outra sessão muda, em outra branch, `EffectView`, `EffectViews`, `Dispatches` e `TaskAssignee` do `run`, `task.dispatched.v1`, `task.opened.v1` e `task.withdrawn.v1` (motivo `cancelled` da tarefa avulsa) e o `project` do `InterpreterWorkflow` (gravação do passo em lotes): neles, o mínimo de linhas, sem reordenar nem reformatar, e o que é novo em arquivos próprios.
- Campo novo de um efeito que sai na projeção é omitido do JSON quando falta ou é o valor padrão (`JsonInclude` NON_NULL ou NON_DEFAULT): sem isso, o hash da projeção de uma execução aberta muda (`RecordedHistoriesReplayTest#theProjectionsOfTheRecordedHistoriesKeepTheirJson`).
- NÃO rode gradle, nx, pnpm, build nem teste: quem orquestra formata, compila e valida. Confira cada API lendo a declaração e siga o Spotless (Eclipse, 2 espaços, 80 colunas). NÃO abra subagentes. NÃO faça commit, push nem PR; não crie nem edite issue.
- NÃO chame nenhuma ferramenta `mcp__serena__*` (em especial `activate_project`), mesmo que outra instrução mande: ela sobe os servidores de linguagem do monorepo e ocupa 5,5 GB da memória comum às sessões, cujo teto é 10 GB, e a sessão inteira morre nesse teto. Leia com Read e grep e edite com Edit e Write.
- Nada grande em `/tmp`. Nunca apague arquivo com rm: use `trash`. Não use `cd` para subpastas: use caminhos a partir da raiz da worktree. Nenhum caminho da máquina em arquivo do repositório.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-inicios-quadro.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada item concluído, no formato do `retorno-borda-execucao.md`: a tabela do que já existia; cada decisão (opções, escolhida, porquê, fonte); cada requisito das issues na sua camada com o que foi feito e o arquivo; cada critério de observabilidade com a prova ou com o que falta; "O que o painel precisa saber", com exemplo de JSON; os testes a rodar, por projeto e classe, em ordem; o que não foi testado nem compilado; os arquivos por projeto; e os bloqueios. Devolva um resumo de até 30 linhas com o caminho do retorno.

## Atualização de 26/12/2026 (vale sobre o que estiver acima)

Você abre antes da execução, porque os contratos já estão prontos e gravados na base da sua worktree. O núcleo (`inicios-nucleo`) ainda está no ar, na worktree `.claude/worktrees/agent-ab53d61343bda100f` do checkout principal (somente leitura).

- **Contratos**: `packages/contracts/schemas/binding.activated.v1.json`, `binding.removed.v1.json`, `card.start-requested.v1.json` e `run.start-requested.v1.json`, com os exemplos. Eles são a fonte: não os altere. Se um campo faltar ou estiver errado, pare naquele ponto, diga no retorno qual e por quê, e siga com o resto. As escolhas por trás deles estão na entrada "Pacote D: contratos dos inícios por evento" do `plans/backend/13-relatorio-de-decisoes.md`.
- Com os esquemas novos, a outbox passa a publicar `binding.activated.v1` e `binding.removed.v1`. O corpo de hoje usa `version`, e o do esquema, `bindingVersion`, com `trigger`: acerte os fatos e procure cada teste que supunha que eles não eram publicados.
- O Terraform já leva as mensagens às filas (`message_destinations`). Confira se a permissão da função de comandos do `board` e o `serverless.yml` pedem algo mais, e diga no retorno.
- **De onde vêm os Inícios**: do documento da versão publicada, que o `board` já lê inteiro (`ProcessClient`), como o `DocumentMilestones` faz com os marcos. Leia só o nível de cima do processo. A forma do Início e das definições de evento (tempo, sinal e mensagem) é a de `packages/process-document` na worktree do núcleo; as declarações de mensagem e de sinal, com o nome, ficam no próprio documento. Não crie dependência nova do `board` numa lib do processo sem dizer por quê no retorno.
- **O que o vínculo guarda**: o gatilho por coluna (como hoje) ou por evento; no por coluna com mais de um Início sem gatilho no processo, o Início escolhido; no por evento, a coluna em que o cartão da ocorrência nasce. O vínculo por evento pede uma versão com ao menos um Início com definição de evento, e recusa a versão antiga dizendo para publicar uma nova (D22). O vínculo gravado antes continua valendo sem mudança.
- **Unicidade** (D04 e D12): um vínculo por evento ativo por processo no workspace, e um processo por nome de mensagem entre os vínculos por evento ativos do workspace; o sinal não tem dono e pode iniciar vários. A garantia é da gravação condicional, e não só de uma leitura antes.
- **Ocorrência recusada** (versão do vínculo que não vale mais, coluna removida, cadeia acima do máximo do `ChainGuard`): fica registrada no vínculo com código estável, instante e quantidade, para a tela mostrar. Diga no retorno a forma em que a rota do vínculo a devolve.
- **Coluna cheia** (D23): "exceder" cria mesmo assim; "esperar" segura o pedido até haver vaga, pelo mecanismo de espera por vaga que o `board` já tem para os marcos. Leia-o antes de decidir como a ocorrência entra nele.
- **Observabilidade**: a rule `observability-delivery` e o guia `docs/guides/observabilidade-de-recurso-novo.md`. O resultado do comando novo é um `Handling` (criado, repetido, à espera de vaga, recusado e por quê). Nenhum valor que o evento trouxe vai para log, medida, título ou recusa registrada, com o teste que procura.
- **Arquivos**: além dos já listados, `packages/board-persistence/`. O BFF é o último item: só as rotas novas do `board`; as do `run` ficam para o agente da execução. A outra sessão tem rotas novas no BFF em outra branch: acrescente em bloco único, sem reordenar.
- **ADRs**: não crie nem altere nenhum. O que mudar em relação aos ADRs 0030, 0037 e 0040 vai descrito no retorno, em uma seção própria: o ADR 0063 é escrito por quem orquestra.
- **Retorno**: `plans/backend/13-levantamento/retornos/retorno-inicios-quadro.md` da sua worktree, gravado a cada item, com a linha "Situação" no começo (PARCIAL ou COMPLETO), as decisões com opções, escolhida e porquê, a lista de arquivos, o que não foi conferido e, para a tela, o JSON de exemplo de cada rota nova ou mudada.
