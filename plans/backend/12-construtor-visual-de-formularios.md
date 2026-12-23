# 12. Construtor visual de formulários

Estado: em andamento | Issue: [#112](https://github.com/mateusmacedo/process-platform/issues/112) | Depende de: 02, 04 | Relatório: [12-relatorio-de-decisoes.md](./12-relatorio-de-decisoes.md)

## Objetivo

Quem administra um processo monta o formulário de uma etapa numa tela visual, de arrastar e soltar, e vê o resultado antes de publicar. É a base das entregas [13](./13-campos-condicionais.md), [14](./14-campos-repetiveis.md), [15](./15-arquivos-no-formulario.md) e [16](./16-validacao-por-api.md).

## Estado atual (com evidência)

Caminhos relativos a `apps/frontend/backoffice/src/app/(painel)/processos`, salvo quando dito.

- Os campos ficam em `node.data.fields` e são editados numa lista do painel de propriedades (`properties/step-fields-editor.tsx`): dá para criar, alterar e remover. Não há como mover, criar em outra posição nem ver o formulário pronto.
- Têm campos a tarefa humana, a aprovação, a etapa e o "para cada" (`model/block-specs.ts`, `hasStepFields`). No "para cada", os campos são o resultado de cada item e não aceitam lista de valores (ADR 0041).
- Cada mudança já é um passo do desfazer (`step-field-commands.ts`), e a digitação seguida na mesma propriedade vira um passo só.
- A ordem dos campos decide a chave de quem repete a chave sugerida (`shared/process/field-keys.ts`), e o backend segue a mesma regra.
- Não existe somente leitura no editor: sem `processes:update`, só o "Salvar rascunho" some.
- O painel já arrasta com o recurso nativo do navegador, na biblioteca de blocos e no quadro. `quadro` e `processos` não se importam (`AGENTS.md` do backoffice), então o quadro serve só de modelo.

## Escopo

Só o painel (`apps/frontend/backoffice`) e o e2e. O formato gravado, os contratos e os serviços não mudam, e nenhuma biblioteca entra.

- **Rota**: `/processos`, sem rota nem item de menu novos. O painel de propriedades mostra o resumo dos campos e o botão "Abrir o construtor".
- **Permissão**: `processes:read` para ver e `processes:update` para alterar.
- **Tela**: uma janela que ocupa a tela inteira, com duas abas: "Montagem" (os tipos de campo, o formulário e as propriedades do campo selecionado) e "Prévia". Desfazer e refazer ficam no topo.
- **Mouse**: arrastar um tipo para a posição desejada e arrastar um campo para reordenar.
- **Teclado**: botão para incluir cada tipo depois do campo selecionado, botões para subir e descer e botão para remover, com o foco mantido e o resultado anunciado.
- **Prévia**: os mesmos controles da tarefa (`TaskFieldInput`), só com os campos que a tarefa mostraria, e a lista dos que ficam de fora.
- **Estados**: sem campos, somente leitura e campo com problema (nome em branco ou repetido, lista sem opções, chave, valor inicial e tipo dos itens).
- **Chaves**: mover, inserir e remover não mudam a chave de nenhum outro campo com nome. Enquanto existe um campo sem nome, a chave do vizinho pode mudar na tela, mas nada é gravado por causa dele.

## Fora de escopo

- Campos condicionais (13), repetíveis (14), arquivos (15) e validação por API (16).
- Somente leitura no restante do editor.
- Os atalhos do editor que atravessam a janela da simulação.

## Passos

- [x] 12.1 Issue, milestone, worktree, plano, relatório e levantamento conferido. Pronto quando os mapas do código foram conferidos por um crítico.
- [x] 12.2 Desenho, com cada escolha no relatório.
- [x] 12.3 Modelo e comandos: `insertStepField` e `moveStepField`, com as chaves preservadas. Pronto quando os testes cobrem o contraexemplo do crítico, o id devolvido e o desfazer.
- [x] 12.4 Construtor: janela, paleta, lista com arraste e botões, propriedades do campo, prévia, somente leitura e atalhos suspensos. Pronto quando os testes de cada componente passam.
- [x] 12.5 Painel de propriedades com o resumo no lugar da lista, e os testes antigos levados para o construtor.
- [x] 12.6 E2E: os 4 specs que usam a lista e um spec do construtor (montar, reordenar com o mouse e com o teclado, desfazer, somente leitura e a ordem na tarefa).
- [x] 12.7 README do backoffice.
- [x] 12.8 Conferência no navegador, pelo painel do Floci.
- [ ] 12.9 Revisão adversarial e esteira local.

## Validação

Um alvo por chamada, pelo `heavy-run` e pela trava comum às sessões: `pnpm format:check`, `pnpm nx sync:check`, `pnpm nx affected -t lint`, `-t typecheck`, `-t test` e `-t build`, `pnpm nx e2e backoffice-e2e` e a análise do Sonar sobre o delta (rule `local-ci-first`).

## Critérios de aceite

Os da issue [#112](https://github.com/mateusmacedo/process-platform/issues/112).

## Riscos

- **Chave trocada ao mover**: a expressão leria outro campo sem erro. O teste compara a chave de cada campo antes e depois.
- **Foco perdido**: com o foco no corpo da página, Delete apagaria o bloco. O foco volta para o construtor, e o atalho fica suspenso.
- **Conferência no Floci a partir da worktree**: o state do Terraform do env `backoffice` fica fora do git, no checkout principal. Ele foi copiado para a worktree, como nas GH-39, GH-53 e GH-100, e volta para lá no fechamento, com um novo `apply`.

## Registro

- 22/12/2026: 12.1 e 12.2 concluídos. O levantamento passou por três leitores e um crítico, que corrigiu quatro afirmações: a fixação das chaves numa passada só, o nome de reserva na prévia, a limpeza das opções (já existe em `parseFields`) e a contagem dos testes afetados.
- 22/12/2026: código do construtor, do resumo e dos atalhos escrito, com os testes unitários e o e2e feitos por três agentes. O painel do Floci passou a montar a worktree, e a tela foi conferida com login e serviços reais. A conferência levou a cinco ajustes (relatório, 12.8), e os testes do modelo acharam um defeito nas chaves, já corrigido (relatório, 12.3).
- 22/12/2026: 12.3 a 12.8 concluídos: 1453 testes de `processos` e 25 e2e dos cinco specs verdes, tipos do painel sem erro. Status update do Project publicado com o cronograma das entregas 12 a 16.
- 22/12/2026: 12.9, revisão adversarial feita (dez achados confirmados e corrigidos, um refutado) e esteira local verde: formatação, `sync:check`, lint, typecheck, 4590 testes do painel, build e as checagens de instruções, Floci e nome. O e2e inteiro teve três falhas ao abrir a página, em 334, que passaram na repetição dos três arquivos e ficaram sem causa identificada (relatório, 12.9). O e2e do construtor ganhou quatro casos de foco e de chave, também verdes. Falta a análise do Sonar, que precisa do PR em rascunho.
