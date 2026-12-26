# Pedido ao agente `fluxo-e-fins-painel`

Descrição: PAINEL e E2E dos eventos intermediários (parte 4) e dos eventos de fim (parte 5) da entrega 13.

Escrito em: 25/12/2026 22:13. Abre com o núcleo do pacote C em commit; a execução pode estar em andamento, e o contrato dela se lê na worktree do agente `fluxo-e-fins-execucao`.

Projeto process-platform. Você trabalha SÓ na worktree isolada em que abriu. O seu resultado entra no pacote C, um PR só com as dez issues (#208, #209, #210, #211, #215, #216, #217, #218, #220 e #221).

Escopo (definição do mantenedor de 25/12/2026): o que tem uso prático num processo interno de empresa. Não crie nada de captura condicional (I5), Link (I6), vários gatilhos (I7 e T4), Cancel, compensação e Transaction (T7) nem coreografia (T8).

## De onde você parte

Leia INTEIROS, antes de escrever:

- os retornos `retorno-fluxo-e-fins-nucleo.md` e, quando existir, `retorno-fluxo-e-fins-execucao.md`, em `plans/backend/13-levantamento/retornos/`;
- os desenhos: `plans/backend/13-partes/04-eventos-intermediarios.md` (D06, D07, D19, 4.2, 4.10, 4.11 e as linhas "Painel" e "E2E" das fatias I1, I2, I3, I4 e I8) e `plans/backend/13-partes/05-eventos-de-fim.md` (D02 a D07, as telas, a observabilidade e as linhas "Painel" e "E2E" das fatias T1, T2, T3, T5 e T6). Vale sempre a opção recomendada;
- as dez issues, em `tmp/bpmn-13/pacote-c/<número>.md` da worktree `.claude/worktrees/GH-185` do checkout principal (somente leitura). A #215 tem "Escopo reduzido", que vale sobre o resto do corpo dela;
- os retornos das telas anteriores: `retorno-182-painel.md` a `retorno-185-painel.md` e `retorno-borda-painel.md`. Problema igual, solução igual, sem estrutura paralela: o editor de data, duração e repetição da borda é o mesmo do evento de tempo no fluxo;
- a fonte final é o código e os contratos: `apps/backend/process/openapi/openapi.yaml`, `apps/backend/run/openapi/openapi.yaml` e `apps/backend/process/src/test/resources/node-types.json`.

A PRIMEIRA entrega é a tabela do que já existe na tela para cada evento, com arquivo e linha. Escreva só o que falta.

## O que mudou depois que o pedido foi escrito (26/12/2026, 01:25)

- O núcleo está em commit na sua base. A seção "O que a tela precisa fazer" do retorno dele é o seu ponto de partida. A execução é escrita ao mesmo tempo, por outro agente (`fluxo-e-fins-execucao`): faça os itens 1 a 5 primeiro e, no 6, leia o contrato na worktree dele, quando o retorno dele já o descrever. Não espere por ele parado: se faltar algo, escreva pelo desenho e diga no retorno o que conferir.
- O catálogo de nós é o **12**, e não o 11 (o 11 fica com a outra sessão). O `node-types.json` do e2e já está copiado.
- **Fim implícito (#220)**: os requisitos 10:10-148 e 10:10-149 não são construídos, e o texto "Caminho sem continuação" não muda. O que muda na tela é o código novo `missing-end`: com Início, o Fim é obrigatório.
- "Aguardar evento" sem evento nenhum deixou de ser aviso e passou a ser erro de publicação (`missing-event-definition`).
- **Tempo que não se calcula no meio do fluxo**: a etapa fica com uma pessoa, com o aviso `timer-not-evaluated`. A simulação e a execução precisam dizer isso em português simples.
- **Texto por código de erro**: use `supportedText` (`src/shared/api/api-result.ts`), que acrescenta o código do atendimento na falha do servidor. Texto novo por código não pode perder esse código.
- **Seletores do e2e**: peça o nome exato (`exact: true`) quando um nome é parte de outro; três cenários reprovaram na esteira por isso. As chaves das rotas simuladas levam o método em minúsculas (`'post /v1/...'`).
- **Teste que dispara um evento `error` na janela** precisa ter quem o escute, senão o Vitest reprova a rodada inteira.

## Entregue, nesta ordem (grave o retorno a cada item)

1. **Não perder dado**: ida e volta de cada definição nova ou ampliada; o bloco `timer` e o prazo do `wait-event` no formato antigo abrem e são gravados sem mudar de comportamento (D07).
2. **Paleta e notação**: os eventos intermediários e de fim no menu de blocos e no canvas, com o símbolo da folha de notação, preenchido no lançamento e vazado na captura (D19), e o Fim de término.
3. **Propriedades**: o tempo com data, duração ou repetição, sem ISO 8601 digitado; a mensagem, o sinal, o erro e a escalação com a declaração e os dados; o marco; o que cada Fim faz, em português simples, inclusive o que o término encerra e que ele não desfaz o que já foi feito.
4. **Validação**: cada código novo no lugar certo, com o texto e o teste.
5. **Simulação**: o tempo do fluxo, o término e os fins com resultado, com o texto da trilha.
6. **Execução**: a linha do tempo, o diagrama e a situação da execução para cada fato novo: o marco, o lançamento sem marco, o vencimento do tempo, o término (o Fim, o nível, as contagens e o aviso do efeito possível), a retirada por término na tarefa e na caixa de tarefas, o desfecho "Concluído" do nível sem Fim e "Caminho sem continuação".
7. **E2E** com o `board`, o `process` e o `run` simulados: um processo interno realista com marco, tempo, mensagem e fim de término, montado pela tela, validado, simulado, publicado e acompanhado; e o caso de erro de validação. Atualize os mundos simulados e os seletores que mudarem.
8. **Testes** de unidade de cada coisa.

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

Grave em `plans/backend/13-levantamento/retornos/retorno-fluxo-e-fins-painel.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada item concluído, no formato do `retorno-borda-painel.md`: a tabela do que já existia; cada decisão (opções, escolhida, porquê, fonte); cada requisito das dez issues na sua camada com o que foi feito e o arquivo; cada critério de aceite que é do painel, com a prova; por qual tela cada recurso é usado; o que entrou nos arquivos que a outra sessão também muda; o que rodou e o que não rodou; os arquivos por projeto; e os bloqueios. Devolva um resumo de até 30 linhas com o caminho do retorno.
