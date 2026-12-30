# Pedido: os achados do revisor (#326, #325 e #365, passo 7)

Leia antes `regras-comuns.md`, `../retornos/acesso-revisor.md` e a entrada 70 do relatório da worktree GH-322, que diz o que se corrige e como.

## qa, primeiro: testes vermelhos

| Achado | O que o teste prova                                                                                                                                                 |
| ------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| M1     | o provedor falha no meio da desativação e a leitura seguinte vem atrasada: a resposta é `identity_unavailable`, e não `204`; e a leitura que decide é forte         |
| M2     | a sessão passa a ser de outra pessoa com o mesmo espaço: as telas remontam, e o que a primeira digitou some                                                         |
| L5     | nesse caso, o último espaço da segunda pessoa é gravado                                                                                                             |
| M3     | enquanto espera, o worker repete a linha no máximo uma vez a cada 4 minutos por instância, com o número de execuções à espera, e para quando a última sai da espera |
| L1     | o comando que acha o próprio recibo na mesma tentativa não conta como repetição                                                                                     |
| L4     | o vínculo gravado no mesmo instante por outro caminho não vira `500`                                                                                                |

Escreva em `src/test`, `src/testFixtures` e nos specs do painel. Diga no retorno as assinaturas que o código precisa ganhar. O Vitest de um arquivo pode, pelo `heavy-run`. Retorno: `../retornos/revisao-qa.md`.

## backend, depois

M1, M3, L1 e L4 em `src/main` de `access` e `run/worker`; os `WHY:` de L2; os comentários de L7 no código. O histórico antigo do `run/worker` continua valendo. Retorno: `../retornos/revisao-backend.md`.

## frontend, depois

M2 e L5. Retorno: `../retornos/revisao-frontend.md`.

## devops, depois

- L6 no `ci.yml`, no job que já compila o Java, sem compilar de novo. Confira antes em que passo o build regrava o arquivo e o que o cache do Nx faz com ele; prove com um contrato alterado à mão.
- O alerta de M3 com a janela de 10 minutos, com o `terraform test` do módulo.
- L7: `run/worker/README.md`, ADR 0058 (adendo), ADR 0032 (limite L2 e L3).

Retorno: `../retornos/revisao-devops.md`.
