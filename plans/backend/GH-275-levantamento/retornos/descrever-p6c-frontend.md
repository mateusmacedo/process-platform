# P6c (frontend): retorno

## Situação

| Spec (em `processos/description/`)     | Resultado na worktree                                  |
| -------------------------------------- | ------------------------------------------------------ |
| `description-screen.spec.tsx`          | 24/24, antes e depois da divisão do hook               |
| `description-changes.spec.tsx`         | 6/6                                                    |
| `description-stalled.spec.tsx`         | 2/2                                                    |
| `description-arrival.spec.tsx`         | 7/7                                                    |
| `description-resume.spec.tsx`          | **1/5: falta `ready-editor.tsx`, fora da minha lista** |
| `shared/hooks/use-suggestion.spec.tsx` | 49/49                                                  |

Com a mudança proposta aplicada numa **cópia do app no scratchpad** (fora do repositório, já apagada), `description-resume` passou **5/5**.

## Pendência: autorizar `processos/ready-editor.tsx`

A sessão de descrição só nasce com `describing` (`ready-editor.tsx:79`), e depois de recarregar o painel nem monta. `editor-layout.tsx` e `process-editor.tsx` não têm `processId` nem `revisionNumber`.
O patch está em `descrever-p6c-ready-editor.diff`, nesta pasta: chama `useResumableDescription`, cria a sessão com `describing || resumable.request` e encerra a retomada no `onClose`. Depois de aplicar, rodar o Biome no arquivo (a ordem dos imports sai fora do padrão) e o `description-resume.spec.tsx`.

## Arquivos (`apps/frontend/backoffice/src`)

Em `app/(painel)/processos/description/`:

- Novos: `proposal-changes.tsx`, `model/proposal-changes.ts`, `request-guard.ts`, `use-resumable-description.ts`, `use-guarded-request.ts`, `use-apply-proposal.ts`, `use-proposal-selection.ts`.
- Alterados: `use-description-flow.ts`, `description-panel.tsx`, `proposal-panel.tsx`, `description-session.ts`.

Fora dela: `shared/hooks/use-suggestion.ts` (`request` aceita um aviso com a chave de idempotência antes do `POST`).
Nenhum spec, `process-editor.tsx`, `editor-layout.tsx`, `process-canvas.tsx` nem SCSS foi alterado por mim.

## Feito

1. Acompanhamento parado: aviso com "Tentar de novo" (`suggestion.retry`), no lugar do aviso de falha.
2. "Antes" e "Depois" dos blocos que já existiam: ramos, ramo padrão, condição, campos, regra de exibição, responsável e ligações.
3. Defeitos: a proposta sem bloco novo aparece; o responsável de bloco existente sai com o nome.
4. Retomada (falta só a linha do `ready-editor`).
5. Divisão: `use-proposal-selection`, `use-apply-proposal` e, para a guarda, `use-guarded-request`. O fluxo foi de 339 para 268 linhas, mesmo com a retomada; a função ainda passa de 80 linhas.

## Decisões

| Questão                                            | Opções                                                                                   | Escolhida e porquê                                                                                                                                                                                          |
| -------------------------------------------------- | ---------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Onde montar a retomada                             | editar `ready-editor` sem aval; reconstruir a sessão no `editor-layout`; pedir o arquivo | pedir: a segunda não tem os dados e a primeira viola o pedido                                                                                                                                               |
| Quando consultar o serviço ao abrir                | sempre; só com guarda na aba                                                             | só com guarda: sem ela não há a base do pedido, e a proposta não poderia ser conferida. Efeito: outra aba, ou armazenamento limpo, não retoma (o desenho da base 3.5 diz "reencontra os pedidos": conferir) |
| Qual pedido retomar                                | guardar só a chave; guardar também o id                                                  | o id, gravado quando o `POST` responde; sem ele (resposta perdida), o último da lista de abertos, cuja ordem o serviço **não foi conferida**                                                                |
| Chave da guarda                                    | uma por aba; uma por espaço, processo e pessoa                                           | a segunda: a visita de outra pessoa ou de outro espaço não apaga a guarda                                                                                                                                   |
| Pedido feito com desenho não salvo                 | retomar; marcar obsoleto                                                                 | obsoleto: o recarregar perde o desenho em que a proposta se baseou                                                                                                                                          |
| Pedido feito dentro de subprocesso                 | navegar de volta; deixar a regra atual                                                   | a regra atual: o editor reabre na raiz, e o nível diferente descarta como obsoleto. **Vale confirmar**                                                                                                      |
| Depois de retomar, o texto da descrição não existe | guardar o texto (proibido); enviar vazio; voltar ao formulário                           | voltar ao formulário em "Pedir de novo", "Tentar de novo" e na última resposta a uma pergunta. As respostas dadas se perdem                                                                                 |
| Ligações no "antes e depois"                       | omitir; mostrar                                                                          | mostrar: inserir um bloco muda a ligação de um que já existia                                                                                                                                               |
| "Nome" e "prazo"                                   | implementar; não                                                                         | não: o contrato não tem operação que os altere (relato do P6b)                                                                                                                                              |
| Biome negado pelo gancho na segunda chamada        | contornar; rodar pelo `heavy-run`, como a mensagem indica                                | `heavy-run`; a primeira chamada, direta, tinha passado                                                                                                                                                      |

## Não testado

- `tsc`/`typecheck`, build, e2e, navegador e Sonar. Pedir a quem orquestra: `pnpm nx typecheck backoffice`.
- Sem spec próprio (pedir ao qa): `model/proposal-changes.ts` (ligações, condição vazia, candidato por expressão, subprocesso), `request-guard.ts` (armazenamento bloqueado, sessão sem `personId`), `use-resumable-description.ts` (falha da lista, pedido perdido) e a retomada com desenho não salvo. A meta de 90% de ramos pode não fechar sem eles.
- Nenhum sinal novo de observabilidade no painel: a retomada usa a leitura e a lista que o serviço já atende. Se quem orquestra quiser medir retomadas, é mudança no BFF.
- Depois de rodar a tabela acima, acrescentei em `proposal-changes.tsx` o texto do candidato "responsável do cartão" (erro de tipo); repeti só o Biome do arquivo e o `description-changes`.
- Cópia de segurança de `src/` antes das edições: `/tmp/claude-backups/20261230_213537/`.
