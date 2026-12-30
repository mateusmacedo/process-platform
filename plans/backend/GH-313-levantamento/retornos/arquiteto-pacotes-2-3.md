# Retorno do arquiteto: desenho dos pacotes 2 e 3

30/12/2026, worktree `GH-322`, leitura no commit `dd7a8f83c`. Nenhum código editado, nenhuma validação rodada.

## Arquivos escritos

- `plans/backend/GH-313-levantamento/desenho-pacote-2.md`
- `plans/backend/GH-313-levantamento/desenho-pacote-3.md`
- este retorno

## Achados que mudam o plano

1. O pacote 2 vem depois do pacote do acesso (entrada 13): o passo 2.3 deixa de criar a lib e passa a usá-la. `packages/idempotency` ainda não existia na leitura.
2. O ADR 0054 (linha 42) decide que o incidente não confere. O 3.3 troca essa decisão, e o ADR muda na mesma entrega.
3. Conferência por linha não cabe nos limites de hoje: 500 células contra 20 por minuto por pessoa e 8 s. O desenho pede rota de lote no worker.
4. Lista dentro do grupo pode passar dos 400 KB de um item do DynamoDB: o desenho limita o grupo a 100 KiB.
5. O `process` não consome a exclusão do espaço: o conjunto de exemplo depende do TTL.
6. O recibo atual do `process` tem hash sem o corpo: o desenho grava os dois formatos, para atravessar implantação e volta.
7. O `access` (permissão `executions:override-check`) e o `identity.tf` (cliente de máquina do `run`) entram no pacote 3.

## Decisões (para o relatório)

P1 a P8 no desenho do pacote 2 e F1 a F5 no do pacote 3, cada uma com opções, escolhida, porquê e fonte.

## Questões abertas, com a recomendação

| Id   | Questão                                      | Recomendação                                          |
| ---- | -------------------------------------------- | ----------------------------------------------------- |
| 2-Q1 | validade do conjunto de exemplo              | 90 dias desde a última gravação, mais exclusão manual |
| 2-Q2 | repetição com o primeiro pedido em andamento | sem reserva; uma transação ganha                      |
| 2-Q3 | restante da #355                             | segue aberta na própria issue                         |
| 3-Q1 | teto da conferência no grupo                 | lote com 50 valores distintos por decisão             |
| 3-Q2 | condição lendo campo da mesma linha          | raiz nova `linha.<campo>`                             |
| 3-Q3 | tamanho do grupo                             | 100 KiB por grupo                                     |
| 3-Q4 | exceção também na tarefa                     | não; confirmar a leitura da #352                      |
| 3-Q5 | quem recebe `executions:override-check`      | só o administrador do espaço                          |

## O que não foi conferido

Marcado em cada ponto dos desenhos. Os principais: roteamento das rotas novas do `process` no BFF e no `serverless.yml`; o que a simulação faz com resposta de campo inexistente; ponto único para medir a tela pronta; esquema de `notChecked` no evento `task.decided.v1`; teto atual dos valores somados em `FormEntries` e `TaskParts`; papéis padrão do `access`; status da chave ausente no `process`.

## O que depende de outros papéis

Tudo da seção 8 de cada desenho. Os desenhos não foram testados: os testes do passo A de cada um reproduzem os casos antes da correção.
