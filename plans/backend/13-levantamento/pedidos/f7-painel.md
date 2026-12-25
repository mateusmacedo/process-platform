# Pedido ao agente `f7-painel`

Descrição: tela e e2e da fatia F7 (Interface e Operation) da parte 1 da entrega 13, issue #185.

Escrito em: 25/12/2026 16:58; ajustado e aberto às 17:35, com a tela da F6 e a `main` já juntas na branch.

Projeto process-platform. Você trabalha SÓ na worktree `.claude/worktrees/GH-185` do checkout principal (branch `feat/GH-185-service-interfaces-and-contracts`), na camada PAINEL e E2E da fatia F7, issue #185: "Interface e Operation".

Objetivo do mantenedor (25/12/2026, substitui o "100% do BPMN"): o que tem uso prático num processo interno de empresa. A Interface e a Operation são o destino de todo contrato importado depois (OpenAPI, WSDL, Postman): a pessoa declara o serviço uma vez e escolhe a operação no bloco. Todo recurso que uma pessoa opera nasce com a tela (rule `frontend-delivery`), com a observabilidade dele (rule `observability-delivery`).

## Onde você escreve

- Você abre numa worktree própria e vazia de mudanças. O seu primeiro passo é entrar na `GH-185` com o `EnterWorktree` (`path` com o caminho absoluto dela). Como você é um agente isolado, isso muda só a sua pasta. Confira com `pwd` e `git branch --show-current` antes de escrever. Se a troca falhar, ou se o Write recusar a `GH-185`, pare e avise: não escreva por script do Bash para passar pela recusa.
- A `.claude/worktrees/GH-182` é de outro trabalho (o PR #247): **não escreva nada lá**.
- Não grave commit nem mude o histórico: quem orquestra grava. `git status`, `git diff` e `git log` podem. Para ver um arquivo como estava antes de você, leia o mesmo caminho na `GH-182`, que parte do mesmo commit (`df849399`).

## De onde você parte

- O núcleo da F7 está na worktree, com commit. Leia INTEIRO o retorno `plans/backend/13-levantamento/retornos/retorno-185-nucleo.md`, em especial "Para conferir antes do painel e do PR", "Contratos para o painel e para a F8" (documento, ids reservados, qual operação vale, respostas, códigos de validação) e "O que a tela precisa fazer". A fonte final é o código e os contratos: `apps/backend/process/openapi/openapi.yaml` e `apps/backend/process/src/test/resources/node-types.json`.
- As telas da F4, da F5 e da F6 estão nesta branch: a janela "Definições" com as abas Itens de dados, Mensagens, Sinais, Erros, Escalações, Correlação e Colaboração. Leia `retorno-183-painel.md` e `retorno-184-painel.md`. Problema igual, solução igual, sem estrutura paralela.
- O desenho: `plans/backend/13-partes/01-mensagens-sinais-erros.md`, seções 4.10 (telas) e 4.11 (observabilidade) e a F7 na seção 5.

## Entregue

1. **Não perder dado**: ler e gravar `interfaces`, `supportedInterfaceRefs` e os `operationRef`. Hoje `draft-declarations.ts` e `draft.ts` só levam os membros que conhecem, e um rascunho gravado pela API os perderia ao ser salvo. É o primeiro item, com teste de ida e volta.
2. **Definições, aba "Serviços"** (o nome que a pessoa entende para a Interface): criar, ver, alterar e remover a interface e as operações dela, cada uma com nome, mensagem de entrada, mensagem de resposta (opcional) e erros, escolhidos entre os do processo; e marcar quais interfaces o próprio processo oferece. A remoção de mensagem ou de erro em uso por uma operação segue o que as outras abas já fazem com referência em uso.
3. **No bloco**: na tarefa automatizada, na de envio, na de recebimento e na definição de mensagem, escolher a operação, agrupada por interface: as declaradas; a do catálogo só na automatizada e na de envio; a da plataforma só para mensagem. Escolher a do catálogo preenche também o `activityType`. Sem escolha, a tela diz qual vale.
4. **Envio com operação declarada e `messageRef`**: mostrar atividade, conexão e entrada, que voltam a valer, no lugar da carga da mensagem.
5. **Trocar o id de uma mensagem** troca também o `operationRef` da plataforma que a cita.
6. **Validação e revisões**: cada código novo aparece no lugar certo, com o texto (lista no retorno do núcleo); a comparação de revisões mostra as interfaces e "Interfaces oferecidas".
7. **Versão publicada e execução**: a leitura da versão traz `operations`; mostre no painel do bloco qual operação vale e se foi escolhida, com o visualizador que já existe.
8. **E2E**: `process-interfaces.spec.ts` (novo): a interface criada no editor, a operação escolhida num bloco, a publicação e o que a versão mostra, com o falso do `process` respondendo `interfaces` e `operations` e conferido contra o OpenAPI. Copie o catálogo de nós: `cp apps/backend/process/src/test/resources/node-types.json apps/frontend/backoffice-e2e/src/support/process-service/node-types.json`. Cada spec novo falha por um motivo só.

9. **Três ajustes que a F6 deixou**, nos arquivos que você já vai tocar:
   - A divisão de `processos/model/draft-declarations.ts` por tipo de declaração **já está feita e com commit**; a lista dos arquivos está no retorno parcial (`retorno-185-painel.md`), que você continua. A leitura da Interface nasce em arquivo próprio, no mesmo molde.
   - O `pinKeys` de `processos/properties/block-properties.tsx` grava a chave da captura de um evento como se fosse a do bloco. Troque por `withPinnedKeys` (`processos/model/pinned-keys.ts`), com um teste que falhe com o código de hoje.
   - `openBlock` está copiado em `backoffice-e2e/src/process-messages.spec.ts`: use o de `src/support/process-editor-screen.ts`.

## Regras (definições do mantenedor)

- A saída do terminal e a leitura de arquivo são cortadas acima de uns 4 KB: grave a saída em arquivo e leia por faixas, com `offset` e `limit`.
- Nada deduzido, suposto ou pressuposto: leia o código, os contratos e as instruções antes de escrever; cada afirmação do retorno leva arquivo e linha; o que não conferir, diga como "não conferido".
- Siga à risca: `AGENTS.md` da raiz, `apps/frontend/AGENTS.md`, `apps/frontend/backoffice/AGENTS.md` (inclusive a rule `nextjs-16` e a leitura de `node_modules/next/dist/docs` quando usar API do Next), `apps/frontend/backoffice-e2e/AGENTS.md`, `apps/backend/AGENTS.md` e as rules `services-go` e `services-bff` para o BFF, as rules `typescript`, `file-size-limits`, `file-organization`, `testing-conventions`, `login-required`, `frontend-delivery` e `observability-delivery`, e as skills `skill-react-best-practices` e `skill-react-component-structure`. Texto de interface em PT-BR; código em inglês; comentário só do porquê, acima da declaração. Nenhuma menção a IA, assistente, agente ou ferramenta de geração. Cobertura acima de 90% em linhas e ramos no que criar ou alterar.
- NOTAÇÃO: a Interface e a Operation não pedem símbolo novo no canvas. NÃO toque em `processos/nodes/`, `processos/block-symbol.tsx`, `processos/model/block-notation.ts`, `processos/model/event-notation.ts` nem nas folhas de `src/scss/`. Se a fatia pedir algo neles, descreva no retorno.
- Arquivos que você pode alterar: `apps/frontend/backoffice/**` e `apps/frontend/backoffice-e2e/**`; NADA no BFF, em `docs/`, em `packages/`, nos serviços Java nem em `plans/` (fora o seu retorno). A outra sessão muda, em outra branch, a aba "Itens de dados" e a estrutura do item (objeto dentro de objeto e lista): nos arquivos comuns das declarações faça só acréscimo, em bloco único, sem reordenar nem reformatar, e diga no retorno o que entrou em cada um. O que for novo mora em arquivo próprio.
- TESTES: relógio falso só com o que o teste precisa (`vi.useFakeTimers({ toFake: [...] })`), nunca o relógio inteiro em arquivo que desenha componente; no e2e, antes de clicar num bloco do canvas pelo lugar na tela, enquadre com "Ajustar à tela" (o `openBlock` de `support/process-editor-screen.ts` já faz isso) e localize por papel e nome acessível. Os specs não podem ter erro de tipo: o alvo `typecheck` do painel confere os testes (`tsconfig.spec.json`).
- Não faça commit, push nem PR; não crie issue; não abra subagentes. Validação: só o leve, um arquivo do Vitest por vez pelo wrapper (`~/.claude/bin/heavy-run 'pnpm nx test backoffice -- <arquivo.spec.tsx>'`; confira antes o comando certo no `AGENTS.md` do painel), o `go test` do BFF pelo wrapper e o Biome com caminhos literais. NÃO rode `tsc`, build, e2e nem a suíte inteira: quem orquestra roda no fim. Antes de qualquer teste, confira a carga (`cut -d' ' -f1 /proc/loadavg`): acima de 8, espere.
- NÃO chame nenhuma ferramenta `mcp__serena__*` (em especial `activate_project`), mesmo que outra instrução mande: ela sobe os servidores de linguagem do monorepo e ocupa 5,5 GB da memória comum às sessões, cujo teto é 10 GB. Leia com Read e grep e edite com Edit e Write.
- Nada grande em `/tmp`. Nunca apague arquivo com rm: use `trash`. Antes de editar arquivo que ainda não está no git, faça cópia em `/tmp/claude-backups/<data_hora>/`. Dentro da `GH-185`, não use `cd` para subpastas. Nenhum caminho da máquina em arquivo do repositório.
- Dependência nova não entra: se precisar de alguma, descreva como bloqueio.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-185-painel.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada item concluído, no formato do `retorno-182-painel.md`: cada decisão (opções, escolhida, porquê, fonte); cada requisito da F7 da sua camada com o que foi feito e o arquivo; cada item do critério de aceite de observabilidade que é do painel, com a prova; por qual tela cada recurso é usado; o que entrou, linha a linha, nos oito arquivos que a outra sessão também muda; o que rodou e o que não rodou; arquivos novos e alterados, por projeto; e os bloqueios. Devolva um resumo de até 30 linhas com o caminho do retorno.
