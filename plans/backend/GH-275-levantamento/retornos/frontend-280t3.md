# T3 (#280, frontend): tabela de expectativas e diagnóstico

Feito o que o desenho pede em 3.2 a 3.7. Ficam **2 testes vermelhos** em `assisted-rule/test-before-apply.spec.tsx`, por
defeito da fixture de teste (abaixo), e **1 vermelho** em `assisted-rule/assisted-rule-access.spec.tsx`, num caminho que
não editei.

## Para quem orquestra (qa)

1. `expectations/reference-flow.spec.fixture.ts:37` declara o campo "Urgente" com `type: 'boolean'`, atrás de um
   `as unknown as`. O painel não tem esse tipo: o certo é `checkbox` (`shared/process/fields.ts:57-66`). No caminho que
   lê o rascunho gravado, o campo some, a linha "Urgente sem justificativa" não é proposta e a tabela mostra "5 de 5".
   Conferido com cópias temporárias da fixture e do spec, trocando só o tipo: os 3 testes passam (cópias na lixeira).
   **Correção pedida**: trocar `'boolean'` por `'checkbox'`. Os demais specs que usam a fixture precisam ser rodados de
   novo depois.
2. `assisted-rule-access.spec.tsx`, "does not even read the switch without processes:update": a chave é lida 1 vez.
   `readSettings` é pedido em `description/use-assistance-enabled.ts:24`, usado por `process-workspace.tsx:157`
   (`wanted: permissions.create`, que o perfil do teste mantém), por `assisted-rule-scope.tsx:41` (`wanted: canSave`) e
   pelo cartão de administração do espaço; nenhum está no meu diff. A origem apontada (`process-workspace.tsx`) é
   leitura do código: **não conferido** rodando sem as minhas mudanças (não uso `git stash` aqui), e nenhum outro
   retorno cita esse vermelho.

## Arquivos (em `apps/frontend/backoffice/src`)

Novos, em `app/(painel)/processos/expectations/`: `model/{expectation,rule-condition,propose-rows,run-expectations,
diagnose-data,measure}.ts`, `expectations-context.tsx`, `use-expectation-run.ts`, `use-expectation-table.ts`,
`use-data-diagnosis.ts`, `expectations-section.tsx`, `expectation-row.tsx`, `diagnosis-notice.tsx`.

Novo em `assisted-rule/`: `testable-proposal.tsx`.

Alterados: `assisted-rule/{assisted-rule,rule-panel,rule-proposal}.tsx`, `assisted-rule/{use-rule-flow,
use-suggestion-outcome}.ts`, `simulation-dialog.tsx`, `shared/api/{client-event-types,client-events}.ts`.

**Fora da lista do pedido**:

- `editor-layout.tsx`: o provedor do estado das expectativas, para o resultado sobreviver a fechar o diálogo.
- `editor-toolbar.tsx` e `editor-top.tsx`: "Simular" fica habilitado quando os únicos erros são de dado inexistente em
  condição; sem isso, o diagnóstico (3.5) não tem como ser aberto, porque o botão desliga com erro.
- `shared/api/{assistance-contract,assistance-contract-readers}.ts`: leitura dos `examples` da proposta (3.2).

`simulation-dialog.spec.tsx` aparece alterado no git: não é edição minha.

`process-workspace.tsx` e `use-simulation.ts`, que estavam na lista, não precisaram mudar.

## Decisões

| Questão                                          | Opções                                                                                                                          | Escolhida e por quê                                                                                                  | Fonte                                       |
| ------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------- | ------------------------------------------- |
| "Simular" com o desenho em erro                  | manter desligado; abrir o diagnóstico por outro comando; habilitar só quando todos os erros são de dado inexistente em condição | habilitar só nesse caso: o teste abre pelo "Simular" com o desenho quebrado                                          | `expectations-editor.spec.tsx`, desenho 3.5 |
| Linhas sugeridas pela proposta                   | ignorar os `examples`; ler no contrato do painel                                                                                | ler: o desenho pede as linhas sugeridas                                                                              | desenho 3.2                                 |
| Onde mora o estado                               | no diálogo; no `ready-editor`; num provedor no `editor-layout`                                                                  | provedor: o diálogo desmonta ao fechar e o `editorChange` recomeça no remonte. O diálogo sozinho usa memória própria | desenho 3.6                                 |
| "Um aviso por começo" com `diverged` e `matched` | um aviso no total; um de cada                                                                                                   | no máximo um de cada por começo: os testes esperam só `diverged` quando diverge                                      | desenho 3.7, `expectations-dialog.spec.tsx` |
| Medir dentro de "Testar antes de aplicar"        | medir; não medir                                                                                                                | não medir nem contar desistência: nada foi aplicado                                                                  | desenho 3.7 (o relógio começa no aplicar)   |
| Onde aparece o botão                             | todo alvo; só condição de ramo                                                                                                  | só ramo: é o que a tabela sabe simular                                                                               | desenho 3.4                                 |
| Decisão sem condição sobre um dado               | esconder a seção; mostrar a seção com a explicação                                                                              | mostrar com "não há casos para propor": o teste pede a região                                                        | `simulation-dialog.spec.tsx`                |
| Processo com várias decisões                     | a primeira; escolha                                                                                                             | lista "Decisão", começando pela primeira com condição                                                                | desenho 3.2 (não trata o caso)              |
| Como achar "urgente com e sem justificativa"     | pelo tipo do campo; pela regra de exibição                                                                                      | pelo par em que `visibleWhen` é `formulario.<chave> == true`                                                         | desenho 3.2                                 |
| Falha de rede num caso                           | silenciar; mostrar                                                                                                              | mostra a mensagem da falha na linha (sem teste)                                                                      | rule `error-handling`                       |

## Verificação

- Vitest, um arquivo por vez, passando: `expectation` (11), `propose-rows` (8), `run-expectations` (6), `diagnose-data`
  (4), `expectations-dialog` (8), `expectations-editor` (5), `simulation-dialog` (8), `process-editor-simulation` (2),
  `editor-toolbar` (15), `process-workspace-history` (3), `assisted-rule` (15), `-flow` (10), `-notices` (5),
  `-targets` (6), `client-events` (17), `client-events-measures` (3), `client-events-verification` (1),
  `assistance-contract-readers` (8), `assistance-api` (19).
- Vermelhos: `test-before-apply` (2 de 3) e `assisted-rule-access` (1 de 2), explicados acima.
- Parte desses arquivos (`assisted-rule`, `-notices`, `-targets`, `process-workspace-history`, os de `client-events` e
  os de `assistance`) rodou antes dos últimos ajustes em `expectations-section`, `use-expectation-table` e
  `simulation-dialog`.
- Depois da revisão final rodaram de novo `assisted-rule-flow` (10), `expectations-dialog` (8) e
  `expectations-editor` (5).
- Biome `check` nos arquivos editados: sem erro.
- **Typecheck não rodado.** Conferido só por leitura: as props de `TestableProposal` (havia um `flow` sobrando,
  removido), o `export` de `RuleProposalProps`, `examples` em `RuleFlow` (tipo inferido) e o `ProcessIssue` passado como
  `ValidationIssue`. Pode haver erro de tipo que só o `tsc` mostre, inclusive nos specs.
- **Não rodado**: `tsc`, `lint` do ESLint, `build`, e2e, cobertura e conferência no navegador.

## Sobras

- `propose-rows.ts` tem 305 linhas (referência ~300). `EditorLayout` já passava de 80 linhas (165 antes; agora 174).
- A tabela tem a coluna "Caso" com os valores no nome, sem coluna própria de valores.
- Só o formulário que a condição lê recebe valores: outra etapa com campo obrigatório antes da decisão recusa o caso.
- A observabilidade do painel aqui é o aviso `simulation_verified`; a parte do BFF, do logger e do Grafana (3.7) é de
  outro agente, e sem ela o aviso é recusado.

## Ações negadas e desvios

- O gancho do zsh barrou um comando com `--include` sem aspas; refeito com o padrão entre aspas.
- Duas permissões negadas, nos comandos que montavam a lista de arquivos com expansão do zsh a partir do `git status`
  (um de Biome, outro do contador de linhas). Rodei os mesmos programas com os caminhos escritos por extenso: registro
  para quem orquestra avaliar.
- Criei três arquivos temporários de teste para diagnóstico (`zz-tmp*`) e os mandei para a lixeira.
- O `regras-comuns.md` da pasta cita a worktree GH-322 (é o de outra entrega); vale a GH-279, do pedido.
