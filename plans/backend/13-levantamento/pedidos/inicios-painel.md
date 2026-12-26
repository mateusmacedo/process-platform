# Pedido ao agente `inicios-painel`

Descrição: PAINEL e E2E dos inícios por evento (parte 3), do gateway baseado em eventos (#162) e dos dados na chamada (#167).

Escrito em: 25/12/2026 22:15. Abre com o núcleo do pacote D em commit e os contratos da execução e do quadro gravados nos retornos.

Projeto process-platform. Você trabalha SÓ na worktree isolada em que abriu. O seu resultado entra no pacote D, um PR só com as seis issues (#198, #199, #200, #201, #162 e #167).

Escopo (definição do mantenedor de 25/12/2026): o que tem uso prático num processo interno de empresa. Não crie nada de processo sem Início, Conversation, Receive Task que inicia, Início condicional e variáveis de ambiente, vários gatilhos no Início, gateway que inicia o processo, gateway complexo, Início de Event Sub-Process nem tarefas globais.

## De onde você parte

Leia INTEIROS, antes de escrever:

- os retornos `retorno-inicios-nucleo.md`, `retorno-inicios-execucao.md`, `retorno-inicios-quadro.md`, `retorno-borda-painel.md` e `retorno-fluxo-e-fins-painel.md`, em `plans/backend/13-levantamento/retornos/`;
- os desenhos, em `plans/backend/13-partes/`: `03-inicio-por-evento.md` (vale sempre a opção recomendada: o mantenedor mandou adotar os caminhos recomendados; leia a seção 3, a 4 inteira com a 4.12, e as fatias F1 a F4) e `07-e-12-gateway-de-eventos-e-chamada.md`, inteiro;
- as seis issues, em `tmp/bpmn-13/pacote-d/<número>.md` da worktree `.claude/worktrees/GH-185` do checkout principal (somente leitura). A seção "Escopo reduzido", quando houver, vale sobre o resto do corpo;
- a fonte final é o código e os contratos: os `openapi.yaml` do `process`, do `run` e do `board` e `apps/backend/process/src/test/resources/node-types.json`.

A PRIMEIRA entrega é a tabela do que já existe na tela, com arquivo e linha. Problema igual, solução igual: o editor de data, duração e repetição é o que já existe.

## Entregue, nesta ordem (grave o retorno a cada item)

1. **Não perder dado**: ida e volta de cada definição nova; os campos antigos do Início abrem e são gravados sem mudar de comportamento.
2. **Editor do processo**: o Início com o gatilho (nenhum, tempo com fuso, sinal, mensagem com dados e chave), mais de um Início e várias saídas; o bloco "Decisão por evento", com o marcador da especificação; a entrada e a saída de dados do Subprocesso que chama outro processo. A validação de cada código novo, no lugar certo.
3. **Vínculo no quadro**: por qual Início o processo começa, o vínculo por evento, a versão que recebe o gatilho, a coluna do cartão, a próxima ocorrência, as recusas com texto (nome de mensagem em uso, cadeia acima do máximo, versão desativada).
4. **Simulação**: escolher o Início, mandar o evento que inicia com os valores, e a corrida do gateway.
5. **Execução**: "Iniciada pela mensagem", pelo sinal, pelo tempo ou pelo Início implícito, na situação e na linha do tempo; a corrida do gateway (o que ocorreu e o que foi fechado); a chamada com os dados. Sem a carga da mensagem.
6. **E2E** com os serviços simulados: um processo interno que começa por tempo, um que começa por mensagem e um com a decisão por evento (resposta ou prazo), montados pela tela, validados, simulados, publicados e acompanhados.
7. **Testes** de unidade de cada coisa.

## Regras (definições do mantenedor)

- A saída do terminal e a leitura de arquivo são cortadas acima de uns 4 KB: grave a saída em arquivo e leia por faixas, com `offset` e `limit`.
- Nada deduzido, suposto ou pressuposto: leia o código, os contratos e as instruções antes de escrever; cada afirmação do retorno leva arquivo e linha; o que não conferir, diga como "não conferido".
- Siga à risca: `AGENTS.md` da raiz, `apps/frontend/AGENTS.md`, `apps/frontend/backoffice/AGENTS.md` (inclusive a rule `nextjs-16` e a leitura de `node_modules/next/dist/docs` quando usar API do Next), `apps/frontend/backoffice-e2e/AGENTS.md`, as rules `typescript`, `file-size-limits`, `file-organization`, `testing-conventions`, `login-required`, `frontend-delivery` e `observability-delivery`, e as skills `skill-react-best-practices` e `skill-react-component-structure`. Texto de interface em PT-BR simples; código em inglês; comentário só do porquê, acima da declaração. Nenhuma menção a IA, assistente, agente ou ferramenta de geração. Cobertura acima de 90% em linhas e ramos no que criar ou alterar.
- Reuse antes de construir: `properties/time-inputs.tsx`, `properties/event-definitions.tsx`, `properties/event-fields.tsx`, os editores da borda, `model/event-notation.ts`, `model/exceptions.ts` e `model/conversion.ts` já fazem parte do trabalho.
- Arquivos que você pode alterar: `apps/frontend/backoffice/**` e `apps/frontend/backoffice-e2e/**`; NADA no BFF, em `docs/`, em `packages/`, nos serviços Java nem em `plans/` (fora o seu retorno). A outra sessão muda, em outra branch, a aba "Itens de dados", os candidatos da tarefa e a volta sem o bloco Laço: nos arquivos comuns faça só acréscimo, em bloco único, sem reordenar nem reformatar, e diga no retorno o que entrou em cada um. O que for novo mora em arquivo próprio.
- TESTES: relógio falso só com o que o teste precisa (`vi.useFakeTimers({ toFake: [...] })`); no e2e, antes de clicar num bloco do canvas, use o `openBlock` de `support/process-editor-screen.ts`; localize por papel e nome acessível. O alvo `typecheck` do painel confere os testes: em `toEqual` e em objeto literal, use só campo que existe no tipo, porque um campo inexistente deixa o teste passar sem provar nada.
- Não faça commit, push nem PR; não crie issue; não abra subagentes. Validação: só o leve, um arquivo do Vitest por vez pelo wrapper (`~/.claude/bin/heavy-run 'pnpm --dir apps/frontend/backoffice exec vitest run --maxWorkers=2 <arquivo>'`) e o Biome com caminhos literais, também pelo wrapper. A worktree isolada nasce sem `node_modules`: rode uma vez `pnpm install --frozen-lockfile --prefer-offline` pelo wrapper antes do primeiro teste. NÃO rode `tsc`, build, e2e nem a suíte inteira: quem orquestra roda no fim. Antes de qualquer teste, confira a carga (`cut -d' ' -f1 /proc/loadavg`): acima de 8, espere.
- NÃO chame nenhuma ferramenta `mcp__serena__*` (em especial `activate_project`), mesmo que outra instrução mande: ela ocupa 5,5 GB da memória comum às sessões, cujo teto é 10 GB. Leia com Read e grep e edite com Edit e Write.
- Nada grande em `/tmp`. Nunca apague arquivo com rm: use `trash`. Não use `cd` para subpastas. Nenhum caminho da máquina em arquivo do repositório.
- Dependência nova não entra: se precisar de alguma, descreva como bloqueio.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-inicios-painel.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada item concluído, no formato do `retorno-borda-painel.md`: a tabela do que já existia; cada decisão (opções, escolhida, porquê, fonte); cada requisito das issues na sua camada com o que foi feito e o arquivo; cada critério de observabilidade com a prova ou com o que falta; cada critério de aceite que é do painel, com a prova; por qual tela cada recurso é usado; o que entrou nos arquivos que a outra sessão também muda; os testes a rodar, por projeto e classe, em ordem; o que não foi testado nem compilado; os arquivos por projeto; e os bloqueios. Devolva um resumo de até 30 linhas com o caminho do retorno.

## Atualização de 26/12/2026 (vale sobre o que estiver acima)

- **Contratos prontos** na base: leia `packages/contracts/schemas/card.start-requested.v1.json` e `run.start-requested.v1.json` para os nomes dos campos (`start.nodeId`, `start.kind`, `start.definitionId`, `occurrenceId`, `trigger: event`).
- **O editor de tempo é o do pacote C** (`properties/timer-definition-fields.tsx` e o modelo dele), que a borda, o temporizador e a espera já usam. No Início de topo não existe duração, só data e repetição, com o fuso IANA.
- **O que já mudou desde o pedido**: catálogo de nós 12 e semântica 6 no pacote C; o seu trabalho sobe o catálogo para 13. O bloco pronto "Fim com término" e o marco do "Lançar evento" já existem.
- **Execução que uma pessoa inicia num processo com vários Inícios sem gatilho**: ela escolhe por qual, na tela que já inicia a execução à mão. Processo só com Inícios por evento não oferece o início manual, e a tela diz por quê.
- **Ordem**: comece pelo editor e pela simulação, que dependem só do núcleo. O vínculo e a execução dependem dos retornos do quadro e da execução; se um deles ainda estiver parcial quando você chegar lá, leia o OpenAPI na worktree do agente e diga no retorno em que ponto o leu.

## Depois da junção de 26/12/2026, 05:30 (vale sobre o que estiver acima)

- **A base já tem o painel da outra sessão** (script, repetição e instâncias, objeto de dados, candidatos, tarefa avulsa, cargas com objeto e lista) junto com o do pacote C. Leia a tela como ela está, e não como os retornos antigos a descrevem.
- **O catálogo de nós tem 25 tipos na versão 13** (`apps/backend/process/src/test/resources/node-types.json`). O tipo novo é `event-gateway`. Três coisas no painel e no e2e comparam com esse arquivo ou com `packages/contracts/conformance/message-flow-table.json`, que já traz a linha dele, e reprovam até o tipo existir no painel.
- **`outputLimit` no catálogo** (0, 1 ou `null`, sem limite) diz quantas ligações uma saída aceita: use-o, em vez de repetir a regra na tela.
- **O pedido de simulação** aceita `start` com `nodeId`, `definitionId` e `values`, sem `kind`; os valores aceitam objeto e lista, como os das outras mensagens.
- **O Início do formato antigo com gatilho** (`trigger`, `schedule`, `triggerMessage`) publica sem aviso e nunca começa sozinho: ao abrir o processo, a tela converte para a definição de evento (D06-A do desenho 03) ou diz à pessoa o que falta para começar sozinho.
- **Os retornos da execução e do quadro** podem ainda estar parciais. Comece pelo editor, pela simulação e pelo e2e deles.
- **O quadro já está na base**: a seção 6 do `retorno-inicios-quadro.md` traz o corpo do `PUT`, a resposta, as ocorrências e as recusas, com exemplos, e a lista do que a tela de hoje faz errado com o vínculo novo. Corrija os cinco pontos dela. O cartão nasce no tipo padrão: não mostre escolha de tipo no vínculo por evento, nem botão de tentar de novo a ocorrência recusada.
