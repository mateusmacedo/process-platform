# sample-stock

Estoque de exemplo do ambiente local: um serviço HTTP pequeno, em Go, que serve de destino à operação importada de um contrato (atividade `http.operation`, do `activity-worker`). Ele não faz parte do produto: só é implantado no Floci, fica fora do `nx release` e o `serverless.yml` não pode ser lido em outro stage.

O contrato está em [`openapi/openapi.json`](./openapi/openapi.json), e é o arquivo que se importa num processo.

## O que cada rota responde

| Rota                                   | Resposta                                                                                      |
| -------------------------------------- | --------------------------------------------------------------------------------------------- |
| `GET /produtos`                        | `200` com a lista de produtos na raiz                                                         |
| `GET /produtos/{codigo}?warehouse-id=` | `200` com campos simples de todos os tipos; `404` declarado                                   |
| `POST /produtos/{codigo}/reservas`     | `201`; `404` e `409` declarados; `503` no produto instável                                    |
| `POST /pedidos`                        | `201`, com objeto e lista no pedido e na resposta; `404` e `409` declarados                   |
| `GET /grande?kib=`                     | `200` com um texto do tamanho pedido; o padrão, 1100 KiB, passa do limite da resposta (1 MiB) |

O resultado depende só do produto, para a conferência ser previsível:

| Código | Resultado                                                 |
| ------ | --------------------------------------------------------- |
| `A-10` | Sempre responde; 20 unidades                              |
| `B-20` | Sempre responde; 5 unidades, e pedir mais dá `409`        |
| `C-30` | Sem estoque: a reserva dá `409`                           |
| `X-90` | Instável: uma reserva recebe `503`, e a seguinte é aceita |
| Outro  | `404`                                                     |

- O estoque não baixa, e nada é gravado.
- A mesma `Idempotency-Key` com o mesmo pedido dá sempre o mesmo número de reserva e de pedido.
- O corpo ilegível e a quantidade menor que 1 dão `400`, que o contrato não declara de propósito: é a recusa que chega ao processo sem um erro da operação.
- A alternância do `X-90` fica na memória da função: com mais de uma instância no ar, a ordem deixa de valer.

## Comandos

```bash
pnpm nx test sample-stock
pnpm nx run sample-stock:deploy     # Floci (configuration padrão)
pnpm nx run sample-stock:remove     # Floci
```

## Parâmetros SSM publicados

| Parâmetro                                                     | Valor                                                                                               |
| ------------------------------------------------------------- | --------------------------------------------------------------------------------------------------- |
| `/process-platform/local/us-east-1/sample-stock/api/id`       | O id da API. A conexão do espaço de trabalho usa `http://floci:4566/_aws/execute-api/<id>/$default` |
| `/process-platform/local/us-east-1/sample-stock/api/base-url` | O endereço visto do host                                                                            |

O destino precisa estar na lista de endereços internos liberados ao `activity-worker` no ambiente local, que já tem `floci:4566`.
