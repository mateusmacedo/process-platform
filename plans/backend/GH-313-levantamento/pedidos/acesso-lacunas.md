# Pedido ao qa: três lacunas que as sabotagens acharam (passo 7)

O detalhe de cada uma está em `../retornos/acesso-sabotagens.md`, seção "Lacunas". O código já existe: os testes devem dar verde hoje e cair com a sabotagem do item correspondente no JSON.

1. Marcador `access-wait`: replay de um histórico com a falha `AccessUnavailable` gravada **sem** o marcador. O histórico sai do que já existe em `run/worker/src/test/resources/histories`, com o tipo da falha trocado; diga no retorno o que foi editado à mão.
2. `run/worker`: `503` por algumas tentativas e depois `403`; a etapa abre, sem esperar para sempre.
3. `GrantPlatformAdmin`: falha em `addToPlatformGroup` com chave; nenhum recibo gravado.

Mesmos limites do pedido `acesso-revisao.md`. Acrescente ao mesmo retorno, `../retornos/revisao-qa.md`.
