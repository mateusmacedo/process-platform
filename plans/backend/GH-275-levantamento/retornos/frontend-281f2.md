# F2 e F4 (#281, frontend): ajuda na tarefa

Caminhos relativos a `apps/frontend/backoffice/src/`.

## Arquivos

Novos:

- `shared/process/field-help.tsx`: botão "Ajudar a preencher", painel, trecho usado, sugestão, substituir ou descartar.
- `shared/process/use-field-help.ts`: pedido `fillField`, releitura antes de inserir, confirmação e desfecho.
- `shared/process/use-task-recheck.ts`: releitura antes de inserir (chave e tarefa) e antes de concluir (sessão e tarefa).
- `shared/api/assistance-field-content.ts`: leitura de trechos, valor e limitações das partes.

Alterados:

- `shared/process/task-decision-dialog.tsx` e `use-task-decision.ts`: ajuda nos campos `text` e `long-text`; releitura antes do `decideTask`.
- `shared/api/assistance-contract.ts`: intenção `fillField`, `target`, `base.processId` opcional.
- `shared/api/assistance-api-fake.ts`: `processId` opcional (exigido pela mudança do contrato).
- `shared/api/assistance-errors.ts`: constante `ASSISTANCE_DISABLED_MESSAGE` (mesmo texto de antes).
- `app/(painel)/processos/description/use-apply-proposal.ts`: relê a sugestão antes de aplicar.

Nada foi movido para `shared`: `PHASE_LABELS`, mensagens e revelação das partes já estavam lá. O "aplicar" das regras
assistidas usa o mesmo `useApplyProposal` (`assisted-rule/use-rule-flow.ts`), então o F4 cobre os dois.

## Testes (um arquivo por vez, pelo `heavy-run`)

Todos verdes. Rodados depois do último ajuste de código: `task-field-help` (19), `use-apply-proposal` (15) e
`task-decision-recheck` (14). Depois deles, só a quebra de linha de um botão em `field-help.tsx`, sem rodada nova.

Antes da extração do `useResolution` e da mudança do comentário: `task-decision-dialog` (16), `task-decision-list` (4),
`task-decision-context` (5), `field-check-dialog` (14), `group-upload-pending` (1), os seis specs de `assisted-rule`
(2, 15, 3, 5, 10, 6), `expectations-editor` (5), `path-adjustment` (4), os specs de `description` (7, 25, 2, 6, 7, 2),
`assistance-api-fake` (5) e `assistance-errors` (12).

Há avisos de `act(...)` no `task-field-help.spec` (recusas do pedido); não investigados.

## Não rodado

- **Biome**: um comando que juntava a última edição (script) e o `biome check --write` foi negado ("não há ninguém na
  tela"), sem dizer qual parte. Fiz a edição pela ferramenta Edit e não refiz o Biome. Rodar nos dez arquivos acima.
- `tsc`/`typecheck`, lint, build, e2e e a suíte inteira.

## Decisões

| Questão                             | Opções                                             | Escolhida e porquê                                                                  |
| ----------------------------------- | -------------------------------------------------- | ----------------------------------------------------------------------------------- |
| Sessão que não responde no concluir | enviar e deixar o `task` recusar; barrar           | barrar, com o digitado mantido: falha fechada                                       |
| Releitura em "Acionar uma exceção"  | só no concluir; em todo `decisions`                | em todo envio: desenho 3.4.7 ("antes de chamar `decisions`")                        |
| Leitura que falha no inserir        | marcar `obsolete`; só avisar                       | só avisar e manter a sugestão: falha de rede não a torna obsoleta                   |
| "Descartar sugestão"                | também durante a geração; só com a sugestão pronta | só pronta: o desfecho é de sugestão concluída; não há "cancelar" no painel do campo |
| F4 com status diferente de `ready`  | mensagem própria; `onObsolete`                     | `onObsolete`, o fluxo que já existe para proposta que não vale mais                 |
| Trechos usados                      | com rótulo da fonte; sem rótulo                    | sem rótulo: o desenho não define o texto (lacuna já apontada pelo QA)               |

## Pendências para quem orquestra

- **Observabilidade (desenho 6.4)**: o evento de navegador quando a releitura barra o envio não foi feito. Não há tipo nem
  nome em `client-events` e o contrato é do BFF. Falta definir o nome, o contrato e o teste.
- Desenho 3.3: rótulo da fonte em cada trecho não feito. Desenho 3.4.7: "tarefa com sucessora" não conferida, porque
  `TaskData` não tem esse campo.
- O OpenAPI do `assistance` ainda precisa aceitar `fillField` e `target` (B2); o corpo enviado não foi conferido contra
  ele. `base` vai com `draftRevision: 0`, `editorChange: 0` e `levelPath: []`, sem `processId`.
- `git status` mostra arquivos que não são meus (`path-explanation-statement.tsx` e specs de explicação e de ajuste).
