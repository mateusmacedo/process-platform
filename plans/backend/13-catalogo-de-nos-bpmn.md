# 13. Catálogo de nós com notação inspirada em BPMN

Estado: concluída em 24/12/2026 | Issue da entrega: [#147](https://github.com/mateusmacedo/process-platform/issues/147) (milestone `13 Catálogo de nós BPMN`) | Depende de: 02, 12 | Relatório: [13-relatorio-de-decisoes.md](./13-relatorio-de-decisoes.md)

## Objetivo

Quem modela um processo em `/processos` acha e reconhece cada nó pelo símbolo da notação BPMN: na biblioteca de blocos, no seletor aberto numa conexão e no canvas. O resultado é uma **notação visual inspirada em BPMN**, sem compatibilidade com BPMN 2.0 (sem importar nem exportar XML): o grafo do produto continua sendo o contrato, e o interpretador do grafo, a única semântica (ADR 0039).

## Estado atual (com evidência)

O que já funciona e não é refeito:

- Biblioteca de blocos agrupada por categoria, com arraste e inserção pelo botão "+" (`processos/block-palette.tsx`), e seletor de bloco na conexão e na ligação solta (`processos/block-picker.tsx`).
- Catálogo de 20 tipos lido do serviço `process` (`GET /node-types`), que limita o que a biblioteca oferece e dá o limite de entrada e o modo de saída (`processos/block-catalog.ts`, `use-block-catalog.ts`).
- Nós de eventos, atividades, desvios, subprocesso e anotação no React Flow (`processos/nodes/`), com raias, exceção presa à borda (traço contínuo ou tracejado) e o símbolo dos desvios (×, ○, +, ↻).
- Regras do grafo em funções puras, sem React Flow (`processos/model/`, ADR 0016).

O que falta:

- A biblioteca e o seletor mostram só texto: sem símbolo, sem busca e sem o nome pelo qual quem conhece BPMN procura o elemento.
- "Aguardar evento" e "Temporizador" são da categoria Eventos e são desenhados como atividade (`nodes/node-types.ts`); as atividades não têm marcador de tipo.
- O ícone do Início não muda com o gatilho (mensagem, agendamento), e o do Evento de exceção não muda com o gatilho (erro, tempo esgotado) (`nodes/event-node.tsx`).

## Escopo

**Modelo do editor (`processos/model`, funções puras)**

- `block-notation.ts`: a notação de cada tipo (forma, marcador, nome equivalente em BPMN, se é adaptação do produto e termos de busca) e a notação de um nó conforme a configuração dele.
- `block-search.ts`: a busca de tipos de bloco, sem acento nem maiúsculas, por começo de palavra, no nome, na dica, no nome em BPMN e nos termos (`block-notation-keywords.ts`).
- `text-match.ts`: a normalização de texto que `search.ts` já tinha, agora com dois consumidores.

**Tela (`processos`)**

- `block-symbol.tsx`: o símbolo da notação, decorativo, usado na biblioteca, no seletor e nos nós.
- Biblioteca e seletor: símbolo, nome em BPMN e campo "Buscar bloco", com o aviso "Nenhum bloco encontrado.".
- Nós do canvas: o símbolo do tipo à esquerda do nome, dentro do bloco de sempre; "Aguardar evento" e "Temporizador" desenhados como eventos. O diagrama da execução herda os nós.
- Painel de propriedades: a legenda da notação do bloco selecionado, que segue a configuração dele.

**Serviço `process`, BFF e contrato**: sem mudança.

**Documentação**: ADR 0016 (a decisão da notação) e README do painel.

## Fora de escopo

- Importar ou exportar XML BPMN 2.0 e conformidade com a especificação.
- Tipos de nó novos; mudança de semântica, de validação, de simulação ou de publicação; campo novo no grafo.
- Troca do React Flow; formas puras do BPMN no lugar do bloco (o arranjo supõe o bloco de 180 por 64).

## Passos

- [x] 13.1 Milestone 23, issue #147 pelo `issue-create.mjs`, worktree `GH-147` e branch `feat/GH-147-bpmn-node-catalog`; plano e relatório.
- [x] 13.2 Modelo: `block-notation.ts`, `block-search.ts` e `text-match.ts`, com testes; `block-symbol.tsx` e o SCSS do símbolo, com testes.
- [x] 13.3 Biblioteca e seletor: símbolo, nome em BPMN e busca, com testes.
- [x] 13.4 Nós do canvas: símbolo e marcador por configuração; "Aguardar evento" e "Temporizador" como eventos, com testes.
- [x] 13.5 E2E do catálogo (`backoffice-e2e`) e documentação (ADR 0016 e README do painel).
- [x] 13.6 Revisão por dimensões, com conferência de cada achado, e correções.
- [x] 13.7 Checagens locais da rule `local-ci-first`, PR em rascunho, esteira verde, Sonar em A e merge.
- [x] 13.8 Conferência final no painel do Floci, com o código na `main`; issue e milestone fechadas, status update no Project e worktree removida.

## Riscos

- **Medida dos blocos**: o arranjo automático e a exceção presa à borda supõem o bloco de 180 por 64. O símbolo entra dentro do bloco, sem mudar a largura mínima.
- **Testes que procuram texto no canvas e na biblioteca**: o símbolo é decorativo (`aria-hidden`) e os nomes "Inserir <bloco>" não mudam, para os testes de unidade e o e2e que já existem continuarem valendo.
- **Tipos sem par exato no BPMN** (Laço, Aprovação): o catálogo os marca como adaptação, em vez de dar um nome BPMN que não vale.
- **Conferência visual**: o painel do Floci só mostra a mudança depois do merge; defeito visual achado ali é corrigido numa rodada só.
- **Máquina**: disco em 95%, e o painel do Floci roda da worktree `GH-116`; conferir os dois antes do 13.8.

## Validação

- Na máquina, uma vez, antes do push: `pnpm format:check`, as checagens de texto (`check-instructions`, `check-floci-only`, `check-legacy-name`), `pnpm nx sync:check`, `pnpm nx affected -t lint` e `-t typecheck` (rule `local-ci-first`). O painel não tem `typecheck` próprio: os tipos dele são conferidos pelo `next build` da esteira.
- No GitHub, desde o PR em rascunho: testes, build, e2e no Chromium e análise do Sonar.
- No Floci, uma vez, no fim: a tela `/processos` no navegador.

## Critérios de aceite

Os da issue [#147](https://github.com/mateusmacedo/process-platform/issues/147).

## Registro

- 24/12/2026: plano criado e 13.1 concluído. Milestone 23 (`13 Catálogo de nós BPMN`, prazo 25/12), issue #147 (`In Progress`, P1, estimativa 5) e worktree `.claude/worktrees/GH-147`, criada da `main` remota (`16795311e`), com as dependências instaladas.
- 24/12/2026: 13.2 a 13.5 concluídos por quatro agentes com listas exclusivas de arquivos (fundação; biblioteca e seletor; nós; e2e e documentação). Validação: os specs do Vitest ligados a cada parte, todos passando; nada de suíte inteira, build ou e2e na máquina.
- 24/12/2026: 13.6 concluído. Revisão em três dimensões com conferência de cada achado: nove achados menores e um ponto extra, nenhum bloqueante. Corrigidos: busca por começo de palavra, termos das variações, legenda da notação no painel de propriedades, texto longo no bloco, contraste no seletor e auxiliares de teste; registrado que o modo do Temporizador não muda o marcador. As correções foram conferidas por um verificador independente (sete itens certos).
- 24/12/2026: checagens locais do 13.7 passando (Biome no repositório inteiro, checagens de texto, `sync:check`, `affected -t lint` e `-t typecheck` e `tsc` do painel).
- 24/12/2026: PR [#148](https://github.com/mateusmacedo/process-platform/pull/148) aberto em rascunho, com 8 commits. Os 12 checks passaram na primeira rodada, com o e2e novo; no Sonar do PR, quality gate `OK`, notas do código novo em A, cobertura do código novo em 99,3%, duplicação em 0%, sem achado aberto nem hotspot.
- 24/12/2026: 13.7 concluído. A esteira do último commit passou nos 12 checks, e o PR #148 entrou na `main` por rebase às 04:41 (`4703312a2` a `ce1ff6a62`); a issue #147 fechou com ele.
- 24/12/2026: 13.8 concluído pela issue [#149](https://github.com/mateusmacedo/process-platform/issues/149). O painel do Floci foi reaplicado do checkout principal, já na `main`, e a tela `/processos` foi conferida no navegador nos dois temas: biblioteca com símbolo, legenda e busca; os 20 tipos no canvas; legenda nas propriedades seguindo o gatilho; seletor da conexão com a busca e contraste de 4,56:1 no ponteiro. Divergência aceita: três atividades com o nome padrão ficam mais largas que os 180 px que o arranjo automático supõe, sem sobreposição. Detalhes e achados do Escoteiro no relatório de decisões.
