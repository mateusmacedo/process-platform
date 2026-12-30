# Retorno do qa: o que o painel faz e nenhum teste prendia (passo 5)

Pedido: `../pedidos/acesso-qa-7.md`. Sem commit, sem container, sem servidor.

## Resultado

- Os itens 1 a 3 estão verdes; cada proteção foi desligada, o teste caiu e o arquivo voltou idêntico.
- Item 4: **4 testes vermelhos** para o frontend e 3 que já passam (guardas).

## Arquivos (`apps/frontend/backoffice/src`)

| Arquivo                                                          | O que tem                                                       | Estado                |
| ---------------------------------------------------------------- | --------------------------------------------------------------- | --------------------- |
| `shared/api/access-api-people.spec.ts`                           | assinatura nova em desativar e reativar                         | 12 de 12              |
| `app/(painel)/administracao/intent-keys-renewal.spec.tsx` (novo) | sucesso troca a chave (5) e dois cliques (5)                    | 10 de 10              |
| `shared/hooks/use-session-expiry-recheck.spec.tsx` (novo)        | uma releitura por minuto no `401`                               | 2 de 2                |
| `layout/workspace-dialog-recent.spec.tsx`                        | relato da recusa; sem status, sem relato daqui                  | 4 de 4                |
| `shared/api/access-api-unavailable.spec.ts` (novo)               | texto do `503` no `access-api`, com texto do servidor diferente | 1 de 1                |
| `layout/active-workspace-recent.spec.tsx` (novo)                 | o último espaço em toda mudança do espaço ativo                 | 4 vermelhos, 3 verdes |

## Sabotagens

| Proteção desligada                                                                                                                                     | Caiu                            |
| ------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------- |
| M3: `renew()` em `person-create-form`, `workspaces-screen`, `members-panel`, `person-actions` (conceder) e `person-activation` (reativar), uma por vez | o teste da própria tela, só ele |
| Chave nova a cada envio (`use-intent-key`)                                                                                                             | os 5 de dois cliques            |
| M5: sem limite de releitura                                                                                                                            | 1                               |
| M7: sem `reportScriptError`                                                                                                                            | 1                               |
| M7: relato também sem status                                                                                                                           | 1                               |
| M8: `access-api` sem a condição do `access_unavailable`                                                                                                | 1                               |

Os arquivos de produção foram alterados só durante cada rodada e restaurados (sha256 igual nas 10). Cópias em
`/tmp/claude-backups/20261230_073238`.

## Vermelhos para o frontend (`layout/active-workspace-recent.spec.tsx`)

| Teste                                                           | Falha hoje                                |
| --------------------------------------------------------------- | ----------------------------------------- |
| por link, grava o espaço novo uma vez                           | esperado `['w-j']`, veio `[]`             |
| por voltar e avançar, grava uma vez a cada mudança              | esperado `['w-j','w-v','w-j']`, veio `[]` |
| abrindo o painel por um link de outro espaço, grava esse espaço | esperado `['w-j']`, veio `[]`             |
| a falha na troca por link vai só no relato, sem aviso na tela   | `reportScriptError` não foi chamado       |

Passam hoje e precisam continuar passando:

- **pelo diálogo de troca, grava uma vez só**: pega a gravação em dobro quando a mudança de endereço também gravar.
- **reabrindo no espaço que já é o último** (com e sem `?espaco=`): hoje passam por vacuidade, porque nada grava fora
  do diálogo.
- O trecho "sem aviso na tela" do teste da falha também é vazio hoje; só vale depois que houver o `PUT`.

O teste monta o `BffSessionProvider` e o `DefaultLayout` reais, então o frontend pode pôr a gravação no hook de sessão,
no `WorkspaceGate` ou no layout.

## Decisões (opções, escolhida, porquê)

1. **Quais telas testar no M3**: as 14 com `useIntentKey`, ou as que continuam abertas depois de gravar. Escolhidas as
   5 que continuam: `person-create-form.tsx`, `workspaces-screen.tsx` (`NewWorkspaceForm`), `members-panel.tsx`
   (`AddMember`), `person-actions.tsx` (`PlatformAdminGrant`) e `person-activation.tsx` (`PersonReactivation`). Nas
   duas últimas, o botão fica até a lista ser relida. As demais fecham o diálogo ou o formulário no sucesso
   (`onClose`, ou `onCancel` no convite), e a chave morre com o componente.
2. **Abrir o painel por um link de outro espaço**: não gravar, ou gravar. Escolhido gravar: a entrada 68 do relatório
   diz "sempre que o espaço ativo muda, por diálogo, link, voltar ou avançar", e reabrir só não grava no espaço que já é
   o último. O pedido não cita a abertura; se a leitura estiver errada, sai um teste.
3. **Onde montar o item 4**: só o `WorkspaceGate`, ou o layout inteiro. Escolhido o layout, para não prender o teste ao
   lugar da implementação.
4. **Dois cliques**: esperar um pedido, ou chaves iguais. O teste aceita os dois (conta chaves distintas), com os dois
   cliques no mesmo `act`, antes de o botão ser desabilitado.

## Não testado

- `tsc`/`typecheck` (o Vitest não confere tipos; rodar, por causa dos specs novos), suíte inteira, `nx`, build e e2e.
- Nada no e2e para o item 4.
- Carga durante as rodadas: entre 4,5 e 6,6 (`uptime`); nenhum estouro de tempo.

## Notei também

- `wire-access-test-kit.ts` ainda usa como texto do servidor o mesmo do painel; o M8 ficou preso no spec novo.
