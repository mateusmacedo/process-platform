# Pedido ao qa: as sabotagens do pacote do acesso, prontas para rodar (passo 6)

Leia antes `regras-comuns.md`, as tabelas de sabotagem de `../retornos/acesso-qa-2.md` a `acesso-qa-5.md`, `../retornos/recentes-backend.md` e `../retornos/acesso-backend-*.md`, e o código que elas citam.

## O que entregar

`../retornos/acesso-sabotagens.json`: uma lista de objetos, uma por proteção:

`{"nome": "...", "projeto": ":access", "testes": "*DynamoReceiptsTest", "arquivo": "apps/backend/...", "de": "trecho exato", "para": "trecho sabotado", "cai": ["nomeDoMetodo"]}`

- `de` ocorre **uma vez só** no arquivo de hoje (confira com um programa que leia o JSON); `para` compila; a troca desliga a proteção de verdade, e não quebra outra coisa.
- `testes` é o filtro do Gradle mais estreito que contém os testes que devem cair.
- De 30 a 40 itens: uma por proteção, e não uma por teste. Obrigatórias: recibo gravado sem o efeito e efeito sem recibo; chave reusada com outro pedido; recibo de outra pessoa; passos do Cognito refeitos na repetição; repetição depois de perder o acesso; `503`, `401` e `403` do `access` em cada um dos cinco serviços; a linha e a medida da indisponibilidade uma vez só; a espera do `run/worker`, a recusa definitiva dele e o marcador de versão do histórico; os últimos espaços (as oito do retorno do backend).
- Para cada proteção sem teste que caia, um item com `cai` vazio: é uma lacuna, e o retorno a explica.

Nada é aplicado: só leitura do código. Retorno, com as lacunas e as decisões: `../retornos/acesso-sabotagens.md`.
