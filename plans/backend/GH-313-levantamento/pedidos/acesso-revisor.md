# Pedido ao revisor independente: o pacote do acesso (#326, parte da #325 e #365)

Você não escreveu nada disto. Procure o que está errado, e não o que está bom.

## O que ler

- O que não tem commit nesta worktree (`git status --short`, `git diff`, e os arquivos novos) e os oito commits da #365 na ponta da branch (`git log --oneline -8`).
- O contrato que o código promete: issues #325, #326 e #365 (`gh issue view <n> -R mateusmacedo/process-platform`, só leitura), `../desenho-acesso.md`, `../desenho-espaco-ativo.md` e as entradas 28, 29, 42 a 69 do relatório da worktree GH-322.

## Onde olhar com mais força

1. **A chave e o recibo** (`packages/idempotency` e `access`): efeito em dobro, recibo sem efeito ou efeito sem recibo, em queda entre dois passos e em duas tentativas simultâneas; passos externos (Cognito) repetidos; chave de uma pessoa que devolve a resposta de outra; dado que a pessoa perdeu o direito de ver devolvido pela repetição.
2. **A falha do `access`** nos cinco serviços: o que devia ser `503` e sai como outra coisa, e o contrário (recusa de permissão que passa a parecer indisponibilidade); `traceparent`, segredo ou identificador em log e medida; a falha contada duas vezes.
3. **O `run/worker` que espera**: histórico antigo em andamento, espera que nunca termina, recusa definitiva tratada como passageira.
4. **O painel**: a chave que não troca depois do sucesso ou troca na nova tentativa; a troca de espaço que mostra dado do espaço anterior; o espaço de outra pessoa na mesma aba; ciclo de releitura.
5. **A checagem `check-idempotency`**: o caso que passa e devia reprovar.
6. O item das issues que ninguém entregou.

## Como responder

Cada achado: gravidade (grave, média, leve), `arquivo:linha`, o cenário concreto com entrada e resultado errado, e como provar. Diga também o que você conferiu e está certo, em uma linha por item, e o que não deu para conferir. Achado sem cenário não entra.

Só leitura: não edite, não rode Gradle, `tsc`, suíte nem `nx`, não suba container. Retorno: `../retornos/acesso-revisor.md` (o único arquivo que você grava).
