# Pedido ao backend: conferência em lote no worker (passo C2 do pacote 3), #352

Valem as `regras-comuns.md`, com a worktree `GH-352`. Leia o `desenho-pacote-3.md` (3.2, 3.3, segurança, observabilidade, desempenho e o passo C2), o ADR 0054 e as decisões do mantenedor na entrada 38 do `GH-313-relatorio-de-decisoes.md`: lote com até 50 valores distintos, e o endereço de célula `<campoDoGrupo>/<linha>/<subcampo>`.

## Arquivos exclusivos

`apps/backend/activity-worker/{cmd,internal}/**`, inclusive os `_test.go` (o ciclo é vermelho, verde e refatoração: mostre o teste falhando antes de cada comportamento), e o README do serviço no que a rota nova muda. Nada de Java, `serverless.yml`, Terraform ou `packages/`: outro agente usa esses arquivos.

## O que entregar

1. A rota de lote da conferência, ao lado da rota de um valor, que continua igual para quem já a chama. O contrato exato (caminho, corpo, resposta e recusas) sai do desenho; o que ele não disser, você escolhe no molde da rota atual e registra, porque o cliente Java do `task` e o do `run` vão nascer dele.
2. Um pedido por valor distinto, em paralelo com limite, dentro de um prazo total que caiba no da Lambda. Um valor que falha não derruba os outros: cada um tem o seu veredito, inclusive o indisponível.
3. A repetição com a mesma chave devolve o mesmo resultado, como hoje, e o limite de pedidos conta valores, e não chamadas, para o lote não virar atalho.
4. A mesma proteção de saída (SSRF), o mesmo cuidado com segredo e o mesmo log sem valor de campo.
5. Observabilidade: uma linha por lote com as contagens por veredito, a medida e o trace, no padrão da rota atual.
6. Os erros previsíveis cobertos por teste: lote vazio, acima do teto, valor repetido, prazo estourado no meio, disputa pela mesma chave.

`go test`, `go vet` e `gofmt` do serviço rodam pelo `heavy-run`.

Retorno: `../retornos/formularios-lote-1.md`, com o contrato final (exemplo de pedido e de resposta), as decisões com opções, o que rodou, a sabotagem de uma linha que derruba cada proteção e o que não foi provado.
