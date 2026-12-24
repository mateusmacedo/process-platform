# 12. Formulários dinâmicos

Estado: concluída em 23/12/2026 | Issue da entrega: [#120](https://github.com/mateusmacedo/process-platform/issues/120) (milestone `12 Formulários dinâmicos`) | Depende de: 02, 04 | Relatório: [12-relatorio-de-decisoes.md](./12-relatorio-de-decisoes.md)

## Objetivo

Quem administra um processo monta o formulário de uma etapa pela tela, sem deploy: arrasta os campos, diz quando cada um aparece, repete grupos em linhas, recebe arquivos e confere valores numa API externa.

## Partes

Uma entrega e uma milestone. Cada parte é uma sub-issue da issue da entrega, com branch, worktree e PR próprios, para o trabalho entrar na `main` aos poucos e cada sessão caber numa parte. O plano e o relatório são um só, este e o [12-relatorio-de-decisoes.md](./12-relatorio-de-decisoes.md).

| Parte | O quê                  | Issue                                                               | Bloqueada por | Estado    |
| ----- | ---------------------- | ------------------------------------------------------------------- | ------------- | --------- |
| 1     | Construtor visual      | [#112](https://github.com/mateusmacedo/process-platform/issues/112) | -             | concluída |
| 2     | Campos condicionais    | [#113](https://github.com/mateusmacedo/process-platform/issues/113) | #112          | concluída |
| 3     | Campos repetíveis      | [#114](https://github.com/mateusmacedo/process-platform/issues/114) | #113          | concluída |
| 4     | Arquivos no formulário | [#115](https://github.com/mateusmacedo/process-platform/issues/115) | #114          | concluída |
| 5     | Validação por API      | [#116](https://github.com/mateusmacedo/process-platform/issues/116) | #115          | concluída |

O formulário mora na etapa do processo e é versionado com ele, em todas as partes.

## Parte 1: construtor visual ([#112](https://github.com/mateusmacedo/process-platform/issues/112))

Quem administra um processo monta o formulário de uma etapa numa tela visual, de arrastar e soltar, e vê o resultado antes de publicar. É a base das outras quatro partes.

### Estado atual (com evidência)

Caminhos relativos a `apps/frontend/backoffice/src/app/(painel)/processos`, salvo quando dito.

- Os campos ficam em `node.data.fields` e são editados numa lista do painel de propriedades (`properties/step-fields-editor.tsx`): dá para criar, alterar e remover. Não há como mover, criar em outra posição nem ver o formulário pronto.
- Têm campos a tarefa humana, a aprovação, a etapa e o "para cada" (`model/block-specs.ts`, `hasStepFields`). No "para cada", os campos são o resultado de cada item e não aceitam lista de valores (ADR 0041).
- Cada mudança já é um passo do desfazer (`step-field-commands.ts`), e a digitação seguida na mesma propriedade vira um passo só.
- A ordem dos campos decide a chave de quem repete a chave sugerida (`shared/process/field-keys.ts`), e o backend segue a mesma regra.
- Não existe somente leitura no editor: sem `processes:update`, só o "Salvar rascunho" some.
- O painel já arrasta com o recurso nativo do navegador, na biblioteca de blocos e no quadro. `quadro` e `processos` não se importam (`AGENTS.md` do backoffice), então o quadro serve só de modelo.

### Escopo da parte 1

Só o painel (`apps/frontend/backoffice`) e o e2e. O formato gravado, os contratos e os serviços não mudam, e nenhuma biblioteca entra.

- **Rota**: `/processos`, sem rota nem item de menu novos. O painel de propriedades mostra o resumo dos campos e o botão "Abrir o construtor".
- **Permissão**: `processes:read` para ver e `processes:update` para alterar.
- **Tela**: uma janela que ocupa a tela inteira, com duas abas: "Montagem" (os tipos de campo, o formulário e as propriedades do campo selecionado) e "Prévia". Desfazer e refazer ficam no topo.
- **Mouse**: arrastar um tipo para a posição desejada e arrastar um campo para reordenar.
- **Teclado**: botão para incluir cada tipo depois do campo selecionado, botões para subir e descer e botão para remover, com o foco mantido e o resultado anunciado.
- **Prévia**: os mesmos controles da tarefa (`TaskFieldInput`), só com os campos que a tarefa mostraria, e a lista dos que ficam de fora.
- **Estados**: sem campos, somente leitura e campo com problema (nome em branco ou repetido, lista sem opções, chave, valor inicial e tipo dos itens).
- **Chaves**: mover, inserir e remover não mudam a chave de nenhum outro campo com nome. Enquanto existe um campo sem nome, a chave do vizinho pode mudar na tela, mas nada é gravado por causa dele.

### Fora de escopo da parte 1

- Campos condicionais, repetíveis, arquivos e validação por API, que são as partes 2 a 5.
- Somente leitura no restante do editor.
- Os atalhos do editor que atravessam a janela da simulação.

### Passos da parte 1

- [x] 12.1 Issue, milestone, worktree, plano, relatório e levantamento conferido. Pronto quando os mapas do código foram conferidos por um crítico.
- [x] 12.2 Desenho, com cada escolha no relatório.
- [x] 12.3 Modelo e comandos: `insertStepField` e `moveStepField`, com as chaves preservadas. Pronto quando os testes cobrem o contraexemplo do crítico, o id devolvido e o desfazer.
- [x] 12.4 Construtor: janela, paleta, lista com arraste e botões, propriedades do campo, prévia, somente leitura e atalhos suspensos. Pronto quando os testes de cada componente passam.
- [x] 12.5 Painel de propriedades com o resumo no lugar da lista, e os testes antigos levados para o construtor.
- [x] 12.6 E2E: os 4 specs que usam a lista e um spec do construtor (montar, reordenar com o mouse e com o teclado, desfazer, somente leitura e a ordem na tarefa).
- [x] 12.7 README do backoffice.
- [x] 12.8 Conferência no navegador, pelo painel do Floci.
- [x] 12.9 Revisão adversarial e esteira local.

### Riscos da parte 1

- **Chave trocada ao mover**: a expressão leria outro campo sem erro. O teste compara a chave de cada campo antes e depois.
- **Foco perdido**: com o foco no corpo da página, Delete apagaria o bloco. O foco volta para o construtor, e o atalho fica suspenso.
- **Conferência no Floci a partir da worktree**: o state do Terraform do env `backoffice` fica fora do git, no checkout principal. Ele foi copiado para a worktree, como nas GH-39, GH-53 e GH-100, e volta para lá no fechamento, com um novo `apply`.

## Parte 2: campos condicionais ([#113](https://github.com/mateusmacedo/process-platform/issues/113))

Estado: concluída | Depende de: #112

O administrador diz quando um campo aparece, conforme o que a pessoa já respondeu no mesmo formulário. Exemplo: o CNPJ só aparece quando o tipo é pessoa jurídica.

### O que já está decidido na parte 2

- O formulário mora na etapa do processo e é versionado com ele.
- A regra é escrita em CEL, montada por menus, e avaliada no painel e no backend. O ADR 0019 é revisto antes do código, porque hoje ele deixa o CEL só no backend.
- Campo oculto não é cobrado nem gravado.

### O que já foi levantado para a parte 2 (22/12/2026, conferir de novo no 12.10)

- O painel não tem biblioteca de CEL: `@bufbuild/cel` não está no `package.json` do painel nem no catálogo do pnpm. A [pesquisa de open source](./pesquisa-open-source.md) diz "já em uso no painel", e isso deixou de valer quando o ADR 0019 foi revisto.
- `@bufbuild/cel` está na 0.6.2 (04/11/2026, Apache-2.0) e pede `@bufbuild/protobuf` `^2.6.2`.
- O montador de condições já existe: `processos/model/condition-builder.ts` escreve e lê `etapas.<bloco>.<dado> <operador> <valor>`. Ele não conhece os campos do próprio formulário, que ainda não têm valor gravado.
- O dialeto trata todo número escrito como decimal (ADR 0019); a avaliação no painel precisa da mesma regra. Os casos comuns ficam em `packages/contracts/conformance/expression-cases.json`.
- O `run` usa a lib `process-cel`; o `task` ainda não avalia expressão. É o `task` que confere a decisão da pessoa, e o interpretador confere os tipos de novo.
- O campo está repetido em `StepField` (`packages/process-graph`), no `TaskForm` do `run` e no do `task`, em `task.dispatched.v1`, nos OpenAPI do `task` e do `run` e em `shared/process/fields.ts` do painel.
- O catálogo de nós está na versão 5 e a semântica, na 3 (`packages/process-graph/README.md`).

### Passos da parte 2

As regras estão no [ADR 0019](../../docs/adr/0019-dados-entre-etapas-e-expressoes-em-cel.md) e no relatório. O campo ganha `visibleWhen`, uma expressão opcional que lê `formulario.<chave>`.

- [x] 12.10 Levantamento refeito e passos escritos. Pronto quando cada passo tem arquivo, teste e critério.
- [x] 12.11 Revisão do ADR 0019 e das instruções que diziam que o painel não avalia CEL (`AGENTS.md` do painel, README de `contracts` e de `process-cel`), e os casos comuns em `packages/contracts/conformance/form-visibility-cases.json`.
- [x] 12.12 Libs e `process`:
  - `process-graph`: `StepField.visibleWhen`; `ExpressionEngine.FORM_ROOT` e o grupo `form` no `Scope`; `FormVisibility`, que devolve os campos visíveis numa passada; `RunFieldValues.check` só com os visíveis, com o motor vindo de `RunActions` e de `RunMigrationData`; a regra no `RunCompiler`.
  - `process-cel`: a raiz `formulario` e o mesmo teto (500 caracteres e 10.000 iterações) para essa regra em todo serviço.
  - `process-document` e o resumo da versão: a propriedade só existe quando preenchida.
  - `process`: validação em `DataRules` (escrita, tamanho, raiz errada, campo que não existe, o próprio campo ou um posterior), comparação de revisões, simulação e OpenAPI.
  - Pronto quando os casos comuns passam em Java, um processo sem regra gera o mesmo resumo de antes e os testes dos projetos tocados passam.
- [x] 12.13 `run` e `task`:
  - contrato `task.dispatched.v1`, a visão do efeito, o incidente e os OpenAPI com `key` e `visibleWhen`, só quando o formulário tem regra;
  - o interpretador e a resolução de incidente com o motor;
  - no `task`, a decisão perde os valores dos campos ocultos antes de ser conferida e gravada, na API e no consumidor.
  - Pronto quando a tarefa com obrigatório oculto conclui, a com obrigatório visível é recusada, o valor de um oculto não sai no evento, e as histórias gravadas repetem sem divergência.
- [x] 12.14 Painel:
  - `shared/process`: a porta da regra, o adaptador com `@bufbuild/cel` carregado sob demanda, os campos visíveis e `validateValues` só com eles, com os casos comuns em TypeScript;
  - tarefa, intervenção e simulação: o campo aparece e some enquanto a pessoa preenche, e o que está oculto não é enviado;
  - construtor: "Quando mostrar" nas propriedades do campo, o resumo da regra no cartão, o aviso da regra que deixou de valer e a prévia com a regra funcionando.
  - Pronto quando os quatro formulários têm teste com campo que aparece, some e reaparece com o valor.
- [x] 12.15 E2E da regra montada, publicada e respondida, documentação, conferência no navegador contra o Floci e esteira completa.

## Parte 3: campos repetíveis ([#114](https://github.com/mateusmacedo/process-platform/issues/114))

Estado: concluída em 23/12/2026 | Depende de: #113

Um grupo de subcampos que se repete em linhas, como a lista de sócios com nome e documento.

### O que já está decidido na parte 3

Grupo com subcampos, um nível só, com teto de linhas. Grupo dentro de grupo fica fora.

### O que já foi levantado para a parte 3 (22/12/2026, conferir de novo no 12.16)

- O ADR 0041 deixou de fora a "lista de objetos com campos", porque "traz objeto aninhado, que o contrato recusa, e um formulário de tabela no painel". A revisão dele vem antes do código.
- O ADR 0035 põe o objeto aninhado como gatilho de revisão do recorte de JSON Schema.
- A lista simples aceita até 100 itens (`StepField.MAX_ITEMS`). A projeção da execução grava `steps` e `activations` no mesmo item do DynamoDB, com limite de 400 KB, e reenvia todo o `data` a cada passo: o teto de linhas e de subcampos sai dessa conta.
- O ADR 0041 avisa que o tipo de campo está repetido em `process-graph`, `run`, `task`, dois esquemas de evento, no OpenAPI do `task` e no painel, e que um tipo novo muda todos de uma vez. O OpenAPI do `run` também o repete.
- As expressões já aceitam `size()`, `in`, `all`, `exists`, `exists_one`, `map` e `filter` sobre listas.

### Passos da parte 3

- [x] 12.16 Levantamento refeito sobre a branch da #113, com os tetos: 50 linhas e 10 subcampos.
- [x] 12.17 Revisão do ADR 0041, com notas no 0019 e no 0035: formato do valor, tetos, conferência por linha, leitura pelas expressões e os lugares em que o grupo não entra.
- [x] 12.18 Contratos e núcleo: `group` e `fields` no `task.dispatched.v1`, linhas no `task.decided.v1`, exemplos e casos de conformidade; `StepField`, a leitura das linhas, o compilador e o documento na `process-graph` e na `process-document`; validação e resumo da versão no `process`. O desenho sem grupo mantém o mesmo resumo, e os históricos gravados continuam passando.
- [x] 12.19 `task` e `run`: a API e o consumidor leem os subcampos e conferem cada linha; o interpretador grava as linhas pela chave; projeção, resposta da API e intervenção.
- [x] 12.20 Painel: grupo e subcampos no construtor; linhas na tarefa, na intervenção, na simulação e na prévia, com o erro na linha e no subcampo; histórico em linhas.
- [x] 12.21 E2E, documentação, conferência no navegador e esteira completa.

### Perguntas do 12.16, respondidas

- Subcampo aceita texto, número, data, escolha e caixa. A condição da parte 2 vale para o grupo inteiro, e não dentro da linha.
- O "para cada" não itera sobre um grupo: o item do contrato é um valor simples.

## Parte 4: arquivos no formulário ([#115](https://github.com/mateusmacedo/process-platform/issues/115))

Estado: concluída em 23/12/2026 | Depende de: #114

A pessoa anexa um arquivo num campo da tarefa, e quem tem permissão o baixa depois pela execução.

### O que já está decidido na parte 4

Envio e download pelo BFF, até 500 KB por arquivo, como no ADR 0036, num bucket do `task`. A URL pré-assinada fica fora; só volta por um ADR novo, se arquivos de vários MiB virarem necessidade real (gatilho do ADR 0036).

### O que já foi levantado para a parte 4 (22/12/2026, conferir de novo no 12.22)

- O ADR 0036 já resolve para o cartão o que o campo precisa: bucket cifrado e versionado pelo módulo `infra/terraform/modules/s3-bucket`, nome e ARN no SSM, chave `<workspace>/<cartão>/<anexo>`, download como `application/octet-stream` com `nosniff` e `no-store`, e a ordem de gravação entre S3 e DynamoDB.
- O arquivo vai em base64 dentro do JSON: 500 KB viram cerca de 683 KB, abaixo dos 5 MiB do repasse do BFF.
- O bucket é dado que sobrevive ao código: dono Terraform, em L2 (ADR 0004). O `task` ainda não usa S3.
- O valor do campo leva só a referência do arquivo, nunca o conteúdo.
- O gatilho de revisão do ADR 0035 cita o campo de arquivo.

### Passos da parte 4

- [x] 12.22 Levantamento refeito em 23/12/2026, com o desenho no ADR 0053.
- [x] 12.23 ADR 0053: dono do arquivo, ciclo de vida, permissões, leitura pelas expressões e limpeza.
- [x] 12.24 Infra: bucket do `task` com a regra que expira o que continua pendente, e o SSM no Floci.
- [x] 12.25 Contratos, núcleo, `task` e `run`: tipo `file`, envio idempotente, conferência na decisão, etiqueta, download pela tarefa e pela execução, recusa na resolução de incidente. Lib `rest-files`, com o que o `board` e o `task` têm em comum no download e na leitura do base64.
- [x] 12.26 BFF: rotas de envio e de leitura em `task_routes.go`.
- [x] 12.27 Painel: tipo no construtor, envio na tarefa, download no histórico do cartão e na tela da execução, que passa a mostrar os dados das etapas.
- [x] 12.28 E2E, documentação, conferência no navegador e esteira completa.

### Perguntas do 12.22, respondidas

- O arquivo não é subcampo de um grupo nesta parte. Virou gatilho do ADR 0053.
- O arquivo usado fica enquanto os dados da execução ficarem. O enviado e não usado sai em cerca de 8 dias.

## Parte 5: validação por API ([#116](https://github.com/mateusmacedo/process-platform/issues/116))

Estado: concluída em 23/12/2026 | Depende de: #115

Conferir o valor de um campo numa API externa enquanto a pessoa preenche, e de novo ao concluir a tarefa.

### O que já está decidido na parte 5

O campo aponta para uma conexão já cadastrada no workspace, e o `activity-worker` faz a chamada. Endereço livre no formulário fica fora, porque abriria acesso à rede interna (SSRF). O tempo de resposta é medido antes do ADR.

### O que já foi levantado para a parte 5 (22/12/2026, conferir de novo no 12.29)

- A conexão é um agregado do `process` (destino, capacidade, limite por minuto e referência do segredo), administrada com `workspace:manage` (ADR 0044).
- O `activity-worker` é a única saída HTTP para fora com as proteções prontas: só as portas 80 e 443, recusa de faixas privadas depois da resolução de nome e sem redirecionamento.
- Ele é um worker do Temporal: só executa o que um workflow agenda, e a chamada seria assíncrona. O caminho até a tela pode usar o tempo real por SSE (ADR 0045).
- Consulta de leitura entre serviços é permitida; operação, só por mensagem (ADR 0024).

### Passos da parte 5

- [x] 12.29 Refazer o levantamento contra a `main` e medir o tempo de ida e volta no Floci: quente, p95 de 244 ms pela Lambda e de 204 ms por um workflow vazio; a frio, de 0,7 s a 11,7 s.
- [x] 12.30 [ADR 0054](../../docs/adr/0054-conferencia-de-campo-por-api-externa.md): caminho da chamada, prazo, cache, repetição, limite por pessoa e o que acontece com a API fora do ar.
- [x] 12.31 Contratos e serviços: configuração da conferência no campo, pedido, resultado e nova conferência ao concluir.
- [x] 12.32 Painel: configuração no construtor e estados "conferindo", aceito, recusado e indisponível.
- [x] 12.33 E2E, documentação, conferência no navegador e esteira completa.

### Perguntas do 12.29, respondidas

- Com a API fora do ar, quem desenha o campo escolhe: concluir e registrar que não foi conferido (padrão) ou não deixar concluir.
- O que decide é o status HTTP; o corpo da resposta não é lido.

## Validação

Em cada parte, um alvo por chamada, pelo `heavy-run` e pela trava comum às sessões: `pnpm format:check`, `pnpm nx sync:check`, `pnpm nx affected -t lint`, `-t typecheck`, `-t test` e `-t build`, `pnpm nx e2e backoffice-e2e` e a análise do Sonar sobre o delta (rule `local-ci-first`).

## Critérios de aceite

Os da issue de cada parte. A entrega termina quando as cinco partes estão na `main`.

## Registro

- 22/12/2026: 12.1 e 12.2 concluídos. O levantamento passou por três leitores e um crítico, que corrigiu quatro afirmações: a fixação das chaves numa passada só, o nome de reserva na prévia, a limpeza das opções (já existe em `parseFields`) e a contagem dos testes afetados.
- 22/12/2026: código do construtor, do resumo e dos atalhos escrito, com os testes unitários e o e2e feitos por três agentes. O painel do Floci passou a montar a worktree, e a tela foi conferida com login e serviços reais. A conferência levou a cinco ajustes (relatório, 12.8), e os testes do modelo acharam um defeito nas chaves, já corrigido (relatório, 12.3).
- 22/12/2026: 12.3 a 12.8 concluídos: 1453 testes de `processos` e 25 e2e dos cinco specs verdes, tipos do painel sem erro. Status update do Project publicado com o cronograma das cinco partes.
- 22/12/2026: 12.9, revisão adversarial feita (dez achados confirmados e corrigidos, um refutado) e esteira local verde: formatação, `sync:check`, lint, typecheck, 4590 testes do painel, build e as checagens de instruções, Floci e nome. O e2e inteiro teve três falhas ao abrir a página, em 334, que passaram na repetição dos três arquivos e ficaram sem causa identificada (relatório, 12.9). O e2e do construtor ganhou quatro casos de foco e de chave, também verdes.
- 22/12/2026, 23:12: o mantenedor apontou que uma milestone por issue estava errado. A divisão em cinco entregas (12 a 16) foi desfeita: ficou uma entrega só, com a milestone `12 Formulários dinâmicos`, a issue da entrega #120 e as cinco partes como sub-issues. As milestones 18 a 21 foram apagadas, e os planos 13 a 16 entraram neste arquivo, com os passos renumerados.
- 22/12/2026, 23:13: 12.9 concluído. PR [#119](https://github.com/mateusmacedo/process-platform/pull/119) aberto em rascunho e análise do Sonar em A: 99,6% de cobertura e 0% de duplicação no código novo, sem achado e sem hotspot. A parte 1 entra na `main` por esse PR.
- 22/12/2026, 23:55: parte 1 na `main` pelo PR [#119](https://github.com/mateusmacedo/process-platform/pull/119) (merge por rebase, `8201132a9`), com a esteira verde na primeira passada. #112 fechada. Parte 2 em andamento: 12.10 e 12.11 concluídos, e o código dividido entre três agentes.
- 23/12/2026: partes 2, 3 e 4 na `main` pelo PR [#139](https://github.com/mateusmacedo/process-platform/pull/139), com um `Closes` por issue, no modo de trabalho novo (rule `local-ci-first`): o código entra primeiro, e a conferência no Floci fica para uma vez só, no fim da entrega.
- 23/12/2026: código da parte 5 completo no PR [#142](https://github.com/mateusmacedo/process-platform/pull/142), que leva também a troca do Floci para a 2.7.0 ([#140](https://github.com/mateusmacedo/process-platform/issues/140)). Faltam a conferência no Floci (12.21, 12.28 e 12.33) e o fechamento.
- 23/12/2026: parte 5 na `main` pelo PR [#142](https://github.com/mateusmacedo/process-platform/pull/142) (merge por rebase, `1b620ad31`).
- 23/12/2026: conferência final no Floci. Um formulário com os cinco recursos foi montado, publicado e respondido pelo painel, e passaram também os roteiros dos campos condicionais e da conferência por API. Os dos campos repetíveis e dos arquivos foram trocados por uma checagem do download, por escolha do mantenedor (relatório, 12.21 e 12.28). A conferência achou um defeito que nenhum teste via: toda conferência de campo terminava em "A API não respondeu". A correção, com o teste que faltava, entra pelo PR [#144](https://github.com/mateusmacedo/process-platform/pull/144), que fecha a entrega.
