# Pedido ao backend: assinaturas das ferramentas de leitura (#276, passo 1.4.5, primeira parte)

Leia antes `regras-comuns.md` (com a worktree `GH-276` no lugar da `GH-322`), as seções 2, 3.1, 3.2, 4.4 e 5 do `../desenho-base-api.md`, o ADR 0065 e as entradas 74, 78 e 79 de `../../GH-275-relatorio-de-decisoes.md`.

## O que entregar

- Na `packages/inference`: ferramenta, chamada e resultado, o laço com limite de chamadas e de voltas, a porta que autoriza e reserva cada volta, os eventos das partes e o determinístico capaz de exercitar tudo isso. Tudo na língua do domínio, sem tipo do LangChain4j nem de fornecedor.
- Assinaturas e o corpo mínimo para os testes do qa compilarem e falharem na asserção. O comportamento vem no passo seguinte. Diga o que cada corpo devolve hoje.
- O contrato, em prosa, para cada caso difícil: excesso de chamadas; ferramenta desconhecida ou com argumento fora do formato; permissão retirada no meio; cancelar e parar durante uma volta; queda entre a volta e a liquidação do gasto; fornecedor que devolve a parte inteira de uma vez; instrução escondida no conteúdo lido.
- O que sai em log e medida em cada desfecho, sem texto do processo nem da pessoa.

## Limites, e por quê

- Só `packages/inference/src/main`. O que o `assistance-core` precisar mudar vai para o retorno, com arquivo e assinatura: ele é o passo seguinte, e as rotas esperam a #322 entrar na `main`.
- O que já compila e passa hoje continua: 98,8% das linhas do `assistance-core` são cobertas por testes que usam esta porta. Se uma assinatura precisar quebrar, diga qual e o porquê, em vez de esconder com sobrecarga.
- Se o desenho tiver lacuna ou contradição, não preencha em silêncio: diga as opções, a que você usou e o porquê.
- Gradle quem roda é quem orquestra, porque só essa rodada prova algo e a máquina aguenta uma validação pesada por vez.

## Retorno

`../retornos/backend-276-ferramentas.md`: arquivos, contrato, corpos mínimos, decisões (opções, escolhida, porquê, fonte), o que muda no `assistance-core` e o que não foi rodado.
