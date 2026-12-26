# Retorno: fatias 8.2 (#163) e 9.8 reduzida (#164), painel e e2e

## Situação

Código e testes escritos até o fim. **Nada foi compilado, lintado, formatado nem testado**: a validação era proibida para mim. O que rodei foi só leitura, `git apply --check` nos patches e `git merge-file` contra a outra frente.

**O editor está ligado na worktree.** Com a autorização da sessão para `blocks.ts`, `conversion.ts` e `block-fields.tsx`, apliquei a mudança direto, e o patch do editor foi para a lixeira (não procurar por ele). O `block-properties.tsx`, que o patch mudava, não é mais tocado.

Resta um patch, recomendado, para dois arquivos que continuam fora da lista. Aplicar da raiz da worktree:

```bash
git apply tmp/friday-13/pacote-163/8-2-9-8-quadro-fora-da-lista.patch
```

O `8-2-9-8-catalogo-fora-da-lista.patch` não é meu: é do agente do serviço e o conteúdo dele já está na worktree. Não aplicar.

O contrato do serviço (`retorno-8-2-9-8-servico.md`) foi conferido contra o código do `task` e o `openapi.yaml` atual: nenhuma divergência.

## Arquivos

### `apps/frontend/backoffice` (relativos a `src/`)

Novos:

- `shared/api/`: `task-process-data-contract.ts`, `task-brief-contract.ts`, `task-api-fake-brief.ts`, `task-brief-test-kit.ts`, `task-process-data-contract.spec.ts`, `task-brief-contract.spec.ts`
- `shared/process/`: `step-facts.tsx`, `task-data-groups.ts`, `use-task-process-data.ts`, `task-process-data.tsx`, `task-brief.tsx`, `task-data-groups.spec.ts`, `task-process-data.spec.tsx`, `task-decision-context.spec.tsx`
- `app/(painel)/processos/tarefas/`: `task-subject.tsx`, `task-inbox-subject.spec.tsx`
- `app/(painel)/processos/model/`: `task-brief-expressions.ts` e o spec
- `app/(painel)/processos/properties/`: `task-subject-field.tsx`, `task-priority-field.tsx` (com specs), `task-brief-fields.tsx` (com spec), `block-issue.ts`, `field-note.tsx`, `task-brief-help.spec.tsx` e `task-text-limits.spec.tsx`

Alterados:

- `shared/api/`: `task-contract.ts`, `task-contract-readers.ts`, `task-api-fake.ts`, `task-api-fake-rules.ts`, `task-api.spec.ts`, `task-api-fake.spec.ts`
- `shared/process/`: `process-data.ts` (só exporta `valueText`, `ValueTextParams` e `NO_VALUE_TEXT`), `process-data-list.tsx` (usa o `StepFacts` extraído dele), `task-decision-dialog.tsx`, `use-task-commands.ts`
- `app/(painel)/processos/tarefas/`: `task-table.tsx`, `prioritize-dialog.tsx`, `use-prioritization.ts`, `use-inbox-actions.ts`
- `app/(painel)/quadro/pending-steps-view.tsx` (o aviso da decisão usa o assunto)
- `app/(painel)/processos/model/`: `blocks.ts`, `conversion.ts`, `conversion.spec.ts` (um teste lista os campos exatos da aprovação, que ganhou dois), `draft-fields.ts` e `draft-fields.spec.ts`
- `app/(painel)/processos/properties/block-fields.tsx` (um import, dois casos no `switch` e os problemas passados ao controle)
- `app/(painel)/processos/properties/field-controls.tsx` (duas ajudas, `issues` opcional em `FieldProps` e o problema de texto longo no `TextField`)

Os sete arquivos de `model/` e `properties/` que já existiam se juntam sem conflito com `feat/GH-182-bpmn-messages` (conferido com `git merge-file`, arquivo a arquivo).

### `apps/frontend/backoffice-e2e` (relativos a `src/`)

- Novos: `process-task-context.spec.ts`, `process-task-brief-editor.spec.ts`, `support/task-service/task-brief.ts`, `task-context.ts` e `task-process-data.ts`
- Alterado: `support/task-service/task-handlers.ts` (305 linhas; a referência é cerca de 300)

### Dentro do patch do quadro (não aplicado)

`quadro/pending-steps-table.tsx` (assunto na célula, com a etapa embaixo quando difere, e nos rótulos dos botões) e `shared/process/reassign-dialog.tsx` (título). Sem ele, no quadro o botão diz "Decidir: <etapa>" e a janela que ele abre diz "Decidir: <assunto>". Vai sem teste novo; os testes de lá montam a tarefa com `fakeTask`, em que o assunto é o nome da etapa, então não devem mudar.

## Decisões

1. **Quem lê os dados.** Opções: a janela, cada tela que a abre ou a própria seção. Escolhida: a seção "Dados do processo". A janela serve quatro telas, e assim nenhuma muda; o formulário não espera nem é redesenhado quando os dados chegam, então o rascunho não se perde.
2. **Dados depois de um comando.** Opções: reler a cada troca da tarefa ou guardar os que ela trouxe. Escolhida: guardar. A resposta do comando vem sem `processData`, e trocar uma pela outra o apagaria.
3. **Tarefa do detalhe que veio sem dados.** Opções: confiar na ausência ou ler uma vez. Escolhida: ler uma vez. A ausência é igual na lista e no detalhe; custa uma leitura a mais na tarefa antiga.
4. **Falha dos dados.** Opções: alerta (`role="alert"`) ou aviso (`<output>`). Escolhida: aviso, com botão de nova tentativa. O alerta da janela é o do formulário, e esta falha não impede decidir. O `404` do detalhe entra aqui, com a mensagem do serviço.
5. **Ordem dos grupos.** Opções: a do serviço ou a inversa. Escolhida: da etapa mais recente à mais antiga, com a primeira aberta, e "Entrada do subprocesso" por último. Etapa cujos campos foram todos cortados não aparece.
6. **Corte.** O texto é o pedido, com singular ("1 campo ficou de fora…"). Sem `executions:read`, a segunda frase não aparece, porque mandaria a pessoa a uma tela que ela não abre. O link abre em outra aba, para não perder o que foi digitado.
7. **Linhas de grupo.** O serviço sugeriu `key` igual ao `id` do subcampo. Opções: isso ou converter do id para a chave. Escolhida: converter, porque o `subfieldKeys` do painel recusa id com hífen, e a coluna sairia com o id no lugar do rótulo.
8. **Tela larga.** Opções: dados ao lado ou abaixo do formulário. Escolhida: abaixo, sempre. O `ConfirmModal` não aceita tamanho e está fora da lista; o pedido dizia "podem ficar ao lado".
9. **Onde o assunto entra.** Opções: só na célula e no título, ou também em botões, avisos e na janela de prioridade. Escolhida: em todos, para o mesmo nome aparecer do começo ao fim. A compensação continua com o nome dela, e o cabeçalho "Etapa" da tabela não mudou.
10. **Bloco de abertura da janela.** Extraído para `task-brief.tsx`, para o `task-decision-dialog.tsx` ficar em 299 linhas.
11. **Forma do assunto e da prioridade no editor.** Opções: tirar a forma só do valor gravado ou guardar a escolha na tela. Escolhida: guardar, partindo do valor. Só pelo valor, "Calcular por expressão" ainda vazio voltaria sozinho para texto.
12. **Reconhecer o texto gravado.** Opções: aceitar qualquer literal do CEL ou só a forma que a tela escreve. Escolhida: só a da tela (aspas simples; escapes de barra, aspa, `\n` e `\r`). `'a' + 'b'`, aspas duplas e outros escapes abrem como expressão, sem reescrever o que a pessoa fez.
13. **Trocar de forma.** De texto para expressão, o valor fica. De expressão para texto, fica se for literal e sai se for cálculo.
14. **Prioridade ausente.** O seletor mostra 5 (padrão) e só grava quando a pessoa escolhe.
15. **Aviso de que os dados são vistos.** Opções: na ajuda das instruções ou na da tarefa com candidatos "qualquer pessoa". Escolhida: na das instruções, sempre visível na tarefa humana e na aprovação, sem depender dos candidatos.
16. **Ligação no painel de propriedades.** Opções: no `map` do `block-fields.tsx`, no `block-properties.tsx` ou no `switch` do `FieldControl`. Escolhida: o `switch`. O `map` conflita com a GH-182, que o reescreveu, e o `block-properties.tsx` não estava autorizado. Para isso, o `FieldProps` passou a levar os problemas do bloco, opcionais, para não quebrar os specs que montam esses props à mão.
17. **Serviço simulado do e2e.** Opções: avaliar o CEL ou receber do teste o que o motor calcularia. Escolhida: receber, por `giveTaskContext({ world, taskId, context })`, com assunto calculado, corte e tarefa antiga. Sem assunto dado, vale o nome da etapa. Os dados vêm da execução simulada, só das etapas do mesmo nível, como no `RunTaskData`.
18. **Dois specs no e2e.** Um da decisão e um do editor, porque são telas e papéis diferentes.
19. **Limite das instruções e do resultado esperado.** Opções: `maxLength`, como a compensação faz, ou só mostrar o problema. Escolhida, conforme o pedido: só mostrar. O controle não mostrava problema nenhum; agora mostra o de `instructions-too-long` e o de `expected-result-too-long` embaixo da ajuda, com a mensagem do serviço, ligado ao campo para o leitor de tela. O texto colado fica inteiro.

## Textos novos da tela

- Janela: "Decidir: <assunto>", "Etapa: <etapa>", "Instruções", "Resultado esperado", "Dados do processo", "Entrada do subprocesso"
- Estados: "Carregando os dados do processo…"; "Esta tarefa não traz dados do processo."; "Os dados do processo não carregaram. <motivo> Você pode decidir mesmo assim."; "Tentar carregar os dados de novo"
- Corte: "N campos ficaram de fora porque os dados passaram do limite."; "1 campo ficou de fora porque os dados passaram do limite."; "Veja todos na execução"
- Editor, assunto: "Assunto"; "Texto"; "Calcular por expressão"; "Texto do assunto"; "Expressão do assunto"; "É o título da tarefa para quem a recebe. Sem assunto, vale o nome da etapa."
- Editor, prioridade: "Prioridade"; "Expressão da prioridade"; "Ajuda quem recebe a tarefa a escolher o que fazer antes. Quem distribui as tarefas pode alterá-la depois."
- Ajuda das instruções: "Quem recebe a tarefa lê este texto antes de decidir e vê também o que as etapas anteriores recolheram."
- Ajuda do resultado esperado: "Quem recebe a tarefa lê este texto antes de decidir."

## O que não foi testado

- Tudo: tipos, Biome, Vitest, Playwright e `next build`. As quebras de linha foram conferidas à mão; rodar `pnpm format` antes do `format:check`.
- Ordem sugerida: aplicar o patch do quadro, formatar, `next build` (é ele que checa os tipos do painel), Vitest de `shared/api/task-*`, `shared/process`, `processos/tarefas`, `processos/properties` e `processos/model`, e depois o e2e.
- Specs do e2e que já existem e abrem a janela passam a ver as instruções e os dados. Procurei por busca de texto seletores que colidissem e não achei nenhum, mas só a execução confirma.
- Nos testes de unidade, abrir a janela com tarefa sem `processData` agora faz uma chamada a mais ao `viewTask`. Não achei teste antigo que conte essas chamadas; os síncronos podem passar a mostrar aviso de `act` no console, que o `vitest.config.mts` não transforma em falha.

## Limites do serviço simulado

- A tarefa sempre nasce com prioridade 5, mesmo com outra no desenho: quem a cria é o `support/execution/task-opening.ts`, fora da lista. Nenhum spec novo depende disso.
- Os dados são lidos da execução a cada pedido, e não guardados na abertura; só difere se um ramo paralelo andar enquanto a tarefa está aberta.

## Fora da lista, para a sessão

- `apps/frontend/backoffice-e2e/AGENTS.md`, item "Tarefas humanas": acrescentar que o assunto calculado, o corte e a tarefa antiga vêm de `giveTaskContext` (`task-service/task-context.ts`) e que os dados do processo só vêm no detalhe.
- `shared/ui/confirm-modal.tsx`: aceitar um tamanho, se os dados devem ficar ao lado do formulário em tela larga.

## Notei também

- A aprovação não tem o campo "Resultado esperado" no catálogo nem no painel, então o `expected-result-too-long` só pode aparecer na tarefa humana.
- O campo da compensação usa `maxLength` de 500, que corta em silêncio o texto colado. Não mexi.

## Dúvidas

1. Os dados abaixo do formulário também em tela larga bastam? Recomendo que sim nesta entrega.
2. O pedido punha o aviso de que os dados são vistos na ajuda das instruções "ou da própria tarefa quando os candidatos são qualquer pessoa". Pus só na das instruções, que aparece sempre. Basta? Recomendo que sim: um segundo aviso repetiria a frase no mesmo painel.
3. O cabeçalho "Etapa" da caixa deve virar "Assunto"? Recomendo manter: a etapa continua na célula, e o e2e confere o nome das colunas.
