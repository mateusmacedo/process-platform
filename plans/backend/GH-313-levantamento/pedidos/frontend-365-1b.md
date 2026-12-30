# Pedido ao frontend: rascunho no histórico e recusa sem espaço (#365)

Trabalhe em `.claude/worktrees/GH-365`. Valem as `regras-comuns.md`, com essa pasta no lugar da `GH-322`. Leia antes o `../desenho-espaco-ativo.md`, o `../retornos/frontend-365-1.md`, o `../retornos/qa-365-1.md` e as entradas 33 e 34 do relatório de decisões.

## 1. Voltar e avançar com rascunho (entrada 33)

- Endereço de outro espaço pelo histórico, com rascunho não salvo: a mesma pergunta da troca pelo diálogo. A tela atual fica montada, com o rascunho, até a resposta.
- **Cancelar** devolve o endereço e a posição no histórico: voltar de novo pergunta de novo, e avançar continua funcionando.
- **Salvar e trocar** só troca se salvou. Falha ao salvar fica na tela, com o rascunho.
- Sem rascunho, ou no mesmo espaço, nada muda.
- Reaproveite as guardas de `core/session/switch-guards`. Leia antes, em `node_modules/next/dist/docs/`, como o App Router trata o histórico e cite o trecho no retorno.
- Recarregar ou fechar a aba com rascunho: confira se já avisa (`beforeunload`); se não avisa, inclua.

## 2. Recusa sem espaço ativo (entrada 34)

- Endereço com espaço a que a pessoa não tem acesso: a sessão fica **sem espaço ativo**. O rodapé diz que nenhum espaço está aberto, o menu lateral não oferece telas de espaço, e o menu do usuário e a saída continuam.
- A tela de recusa oferece escolher um espaço dela, pelo mesmo diálogo. Nada é gravado no `sessionStorage` nem na conta até a escolha.
- O `SessionGate` não pode mandar para `/sem-acesso` quem tem outros espaços: são casos diferentes.
- Nenhuma chamada à API com o espaço recusado nem com outro no lugar dele.

## 3. Documentos

`apps/frontend/backoffice/AGENTS.md` e `apps/frontend/backoffice-e2e/AGENTS.md` ainda descrevem o seletor do cabeçalho e o `localStorage`: ponha no estado novo, inclusive `support/workspaces.ts`.

## Retorno

`plans/backend/GH-313-levantamento/retornos/frontend-365-1b.md`, na `GH-322`: arquivos, decisões com opções, os testes que o qa precisa escrever ou mudar e o que não foi conferido.
