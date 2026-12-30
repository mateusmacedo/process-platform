# Pedido ao frontend: correção dos achados da revisão (#365)

Leia antes `regras-comuns.md`, `../retornos/revisor-365.md` (M1 a M6 e B1 a B4), `../retornos/qa-365-3.md` (46 testes vermelhos, com o motivo de cada um, e o inventário dos formulários) e a entrada 49 de `../../GH-313-relatorio-de-decisoes.md`, que diz como corrigir. Worktree `GH-365`.

## O que entregar

- Os 46 testes verdes, sem que nenhum dos que já passavam falhe.
- M1: a pessoa fica guardada junto do espaço da aba, em chave própria ao lado da `backoffice-workspace`. Espaço guardado sem pessoa não é usado: a origem dele é desconhecida.
- M2: "Sair" pergunta pelas mesmas guardas da troca. Se a pessoa cancela, a sessão continua.
- M3: "Trocar sem salvar" descarta o comando ainda não enviado do quadro; o que está em voo termina.
- M4: uma forma só de inscrever um formulário na guarda, reaproveitada por todos, no lugar de uma cópia por tela. O "salvar e trocar" só aparece onde o formulário sabe salvar.
- M4, a lista "sem teste" do qa: leia cada arquivo e classifique em rascunho que se perde (inscreva), grava a cada mudança ou só estado de tela. O retorno traz a classificação de todos, para o qa escrever o teste do que você inscrever.
- M5: `backoffice/README.md`, `docs/guides/backoffice-nova-pagina.md` e o `AGENTS.md` do painel dizem o que o código faz. O último espaço por pessoa na conta ainda não existe (vem com o pacote do acesso): não o descreva como pronto.
- M6 e B1 a B4 como a revisão descreve.

## Limites, e por quê

- Só `apps/frontend/backoffice`, menos specs e `*-test-kit*`, e os documentos de M5. Teste que parece errado vai para o retorno, porque quem muda o teste não pode ser quem precisa que ele passe.
- Um arquivo do Vitest por vez pelo `heavy-run` pode. `tsc`, suíte inteira, `nx` e e2e são de quem orquestra.
- Leia a rule `nextjs-16` antes de mexer em rota, proxy ou provider.

## Retorno

`../retornos/frontend-365-3.md`: arquivos, o que mudou por achado, a classificação dos formulários, as decisões (opções, escolhida, porquê, fonte), a sabotagem que prova cada proteção e o que não foi rodado.
