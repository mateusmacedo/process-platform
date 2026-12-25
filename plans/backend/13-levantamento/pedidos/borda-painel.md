# Pedido ao agente `borda-painel`

Descrição: tela e e2e dos eventos de borda (fatias B1, B2, B3, B4 e B5 da parte 2 da entrega 13), issues #189 a #193.

Escrito em: 25/12/2026 19:41; ajustado às 20:36. Abre com o núcleo do ciclo já com commit na branch do pacote e com a execução da borda ainda nos testes, em outra worktree.

ATENÇÃO, a execução ainda não está na sua base: leia o contrato dela, somente leitura, em `.claude/worktrees/agent-a92827928fbc379f4` do checkout principal (`apps/backend/run/openapi/openapi.yaml`, `packages/contracts/schemas/run.boundary-triggered.v1.json` e `plans/backend/13-levantamento/retornos/retorno-borda-execucao.md`), e copie-o para o seu retorno com a data da leitura. O simulador do e2e confere pedido e resposta contra o OpenAPI da sua própria worktree: escreva os testes da execução contra o contrato novo e diga no retorno quais só passam depois da junção. Nada disso autoriza alterar arquivo fora de `apps/frontend`. Os nomes do contrato da ocorrência estão combinados entre a execução e o painel: em `RunBoundary`, `occurrence` (inteiro ou nulo: o número da ocorrência que o relógio espera) e `occurrences` (inteiro ou nulo: o total, quando o ciclo tem fim); no fato `run.boundary-triggered.v1` e no item da linha do tempo, `occurrence` (inteiro, ausente sem ciclo). A execução do ciclo entra depois da sua entrega; escreva a leitura já com esses campos opcionais.

Projeto process-platform. Você trabalha SÓ na worktree isolada em que abriu. O seu resultado entra na branch `feat/GH-185-service-interfaces-and-contracts`, o pacote das issues #185 e #189 a #193. Sua camada é o PAINEL e o E2E.

Objetivo do mantenedor (25/12/2026): o que tem uso prático num processo interno de empresa. O evento de borda é o "se passar de dois dias, avise o gerente", o "se faltar estoque, siga por aqui" e o "se o cliente cancelar, pare a análise", preso à atividade. Todo recurso que uma pessoa opera nasce com a tela (rule `frontend-delivery`).

## De onde você parte

Leia INTEIROS, antes de escrever:

- os retornos do núcleo, da execução e do ciclo, em `plans/backend/13-levantamento/retornos/`: `retorno-borda-nucleo.md` ("JSON do documento", "Catálogo de nós, versão 10", "Códigos novos da validação", "Simulação" e "O que a tela precisa fazer"), `retorno-borda-execucao.md` (o que a leitura da execução e a linha do tempo trazem) e `retorno-ciclo-nucleo.md` (o ciclo e a tabela do que a pessoa aciona);
- o desenho, `plans/backend/13-partes/02-eventos-de-borda.md`: E02, E12, E15 a E18, E23, E25 e E26 da seção 3, as seções 4.10 (telas) e 4.11 (observabilidade) e, na 5, as linhas "Painel" e "E2E" das fatias B1 a B5. Das fatias B6 a B9 (condicional, múltiplo, compensação, subprocesso de evento) não crie nada, nem "exige todos";
- as cinco issues, em `tmp/bpmn-13/pacote-b/{189,190,191,192,193}.md` da worktree `.claude/worktrees/GH-185` do checkout principal (somente leitura);
- os retornos das telas da parte 1, `retorno-182-painel.md`, `retorno-183-painel.md`, `retorno-184-painel.md` e `retorno-185-painel.md`. Problema igual, solução igual, sem estrutura paralela;
- a fonte final é o código e os contratos: `apps/backend/process/openapi/openapi.yaml`, `apps/backend/run/openapi/openapi.yaml` e `apps/backend/process/src/test/resources/node-types.json`.

A PRIMEIRA coisa a fazer é a tabela do que já existe na tela para a borda, com arquivo e linha: a parte 1 já fez a definição de erro, escalação, sinal e mensagem no evento. Escreva só o que falta.

## Entregue, nesta ordem (grave o retorno a cada item)

1. **Não perder dado**: ler e gravar a definição `timer` com `timeDate`, `timeDuration` e `timeCycle`, com teste de ida e volta. Um desenho no formato antigo (`timeout`) abre mostrando o prazo como duração, e a edição grava a definição nova (E26).
2. **A borda no canvas**: o nome "Evento de borda" (o catálogo do núcleo já usa); soltar em qualquer das oito atividades e mover pela borda dela; contorno sólido quando interrompe e tracejado quando não; o símbolo do gatilho (relógio, erro, escalação, sinal, mensagem) da folha de notação que já existe. "Adicionar evento de borda" no painel da atividade.
3. **Propriedades**: escolher o gatilho; data ou duração ou repetição, uma só, com campos que a pessoa entende (data e hora; quantidade e unidade; "a cada" com o número de vezes) e a opção de escrever uma expressão; "Interrompe a atividade", travado em erro e gravado `false` ao criar a borda de escalação. A pessoa não digita ISO 8601: a tela monta. A expressão mostra os dados do que veio antes da atividade.
4. **O que a pessoa registra**: na semântica 5 a pessoa aciona a borda de erro e a de escalação, com ou sem definição. O editor para de gravar `exceptionTrigger: 'error'` em toda borda que ganha uma definição. Confira no `retorno-ciclo-nucleo.md` se a borda sem definição ainda precisa dele e siga o que o núcleo aceita. O diálogo da tarefa ("registrar exceção") mostra só as que a tarefa traz.
5. **Validação**: cada código novo aparece no lugar certo, com o texto; a lista está nos dois retornos do núcleo.
6. **Simulação**: `boundaryTimers` na etapa aberta, o vencimento de cada relógio, entregar mensagem e sinal na borda, e as três variantes novas da trilha com texto.
7. **Execução**: as bordas armadas na ativação, com nome, gatilho, se interrompe, vencimento e, no ciclo, a ocorrência e quantas faltam; o disparo no diagrama e na linha do tempo, com o texto de cada fato (qual gatilho, se interrompeu, o instante previsto, quantos itens do "para cada" foram cancelados, o código do erro que casou, e a origem quando foi a pessoa); o aviso de que o efeito externo de uma atividade automática interrompida pode ter ocorrido; o texto do incidente perto do teto do histórico, se o retorno da execução do ciclo já o trouxer.
8. **E2E**: `process-boundary-events.spec.ts`, `process-boundary-timer.spec.ts`, `process-boundary-errors.spec.ts` e `process-boundary-messages.spec.ts`, com os falsos do `process`, do `run` e do `task` conferidos contra o OpenAPI. Copie o catálogo de nós: `cp apps/backend/process/src/test/resources/node-types.json apps/frontend/backoffice-e2e/src/support/process-service/node-types.json`. Cada spec falha por um motivo só. Os que citam "Evento de exceção" mudam para o nome novo.

## Regras (definições do mantenedor)

- A saída do terminal e a leitura de arquivo são cortadas acima de uns 4 KB: grave a saída em arquivo e leia por faixas, com `offset` e `limit`.
- Nada deduzido, suposto ou pressuposto: leia o código, os contratos e as instruções antes de escrever; cada afirmação do retorno leva arquivo e linha; o que não conferir, diga como "não conferido".
- Siga à risca: `AGENTS.md` da raiz, `apps/frontend/AGENTS.md`, `apps/frontend/backoffice/AGENTS.md` (inclusive a rule `nextjs-16` e a leitura de `node_modules/next/dist/docs` quando usar API do Next), `apps/frontend/backoffice-e2e/AGENTS.md`, as rules `typescript`, `file-size-limits`, `file-organization`, `testing-conventions`, `login-required`, `frontend-delivery` e `observability-delivery`, e as skills `skill-react-best-practices` e `skill-react-component-structure`. Texto de interface em PT-BR simples; código em inglês; comentário só do porquê, acima da declaração. Nenhuma menção a IA, assistente, agente ou ferramenta de geração. Cobertura acima de 90% em linhas e ramos no que criar ou alterar.
- Reuse antes de construir: `properties/time-inputs.tsx`, `properties/event-definitions.tsx`, `properties/event-fields.tsx`, `model/event-notation.ts`, `model/exceptions.ts` e `model/conversion.ts` já fazem parte do trabalho.
- Arquivos que você pode alterar: `apps/frontend/backoffice/**` e `apps/frontend/backoffice-e2e/**`; NADA no BFF, em `docs/`, em `packages/`, nos serviços Java nem em `plans/` (fora o seu retorno). A outra sessão muda, em outra branch, a aba "Itens de dados", os candidatos da tarefa e a volta sem o bloco Laço: nos arquivos comuns faça só acréscimo, em bloco único, sem reordenar nem reformatar, e diga no retorno o que entrou em cada um. O que for novo mora em arquivo próprio.
- TESTES: relógio falso só com o que o teste precisa (`vi.useFakeTimers({ toFake: [...] })`); no e2e, antes de clicar num bloco do canvas, use o `openBlock` de `support/process-editor-screen.ts`; localize por papel e nome acessível. O alvo `typecheck` do painel confere os testes: em `toEqual` e em objeto literal, use só campo que existe no tipo, porque um campo inexistente deixa o teste passar sem provar nada.
- Não faça commit, push nem PR; não crie issue; não abra subagentes. Validação: só o leve, um arquivo do Vitest por vez pelo wrapper (`~/.claude/bin/heavy-run 'pnpm --dir apps/frontend/backoffice exec vitest run --maxWorkers=2 <arquivo>'`) e o Biome com caminhos literais, também pelo wrapper. A worktree isolada nasce sem `node_modules`: rode uma vez `pnpm install --frozen-lockfile --prefer-offline` pelo wrapper antes do primeiro teste. NÃO rode `tsc`, build, e2e nem a suíte inteira: quem orquestra roda no fim. Antes de qualquer teste, confira a carga (`cut -d' ' -f1 /proc/loadavg`): acima de 8, espere.
- NÃO chame nenhuma ferramenta `mcp__serena__*` (em especial `activate_project`), mesmo que outra instrução mande: ela ocupa 5,5 GB da memória comum às sessões, cujo teto é 10 GB. Leia com Read e grep e edite com Edit e Write.
- Nada grande em `/tmp`. Nunca apague arquivo com rm: use `trash`. Não use `cd` para subpastas. Nenhum caminho da máquina em arquivo do repositório.
- Dependência nova não entra: se precisar de alguma, descreva como bloqueio.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-borda-painel.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada item concluído, no formato do `retorno-185-painel.md`: a tabela do que já existia; cada decisão (opções, escolhida, porquê, fonte); cada requisito das cinco fatias na sua camada com o que foi feito e o arquivo; cada critério de aceite que é do painel, com a prova; por qual tela cada recurso é usado; o que entrou nos arquivos que a outra sessão também muda; o que rodou e o que não rodou; arquivos novos e alterados, por projeto; e os bloqueios. Devolva um resumo de até 30 linhas com o caminho do retorno.
