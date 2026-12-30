# Pedido ao backend: pacote 1, passo 0 e a rota de situação do `access`

Objetivo: o código compilar com as assinaturas novas, para o qa escrever os testes que falham, e o `access` responder a situação de um espaço a outro serviço.

Valem as `regras-comuns.md`. O desenho é o `../desenho-pacote-1.md`: leia as seções 1, 2, 5, 6 e 7. A seção 4 (trace) ainda está sendo corrigida pelo arquiteto: não use nem escreva nada dela agora. O desenho não foi executado; se ele contradisser o código, vale o código, e você relata no retorno.

## Fazer, nesta ordem

1. **Passo 0** (seções 6 e 7): portas, records, casos de uso e construtores novos em `apps/backend/{access,board,integration,run}/core/src/main`, o cliente em `packages/machine-client/src/main`, a constante de `packages/outbox/.../MetricLines.java` e o `ErrorMapper` do `integration`. O corpo do que ainda não foi feito lança `UnsupportedOperationException`. Todo construtor que ganha parâmetro mantém a forma antiga, que delega à nova. A forma antiga mantém o comportamento de hoje, porque os testes atuais continuam passando por ela.
2. **Passo 1.2a**: a rota `GET /workspaces/{id}/status` completa, em `apps/backend/access/{core/src/main,src/main}` e em `apps/backend/access/openapi/openapi.yaml`. O contrato é gerado: diga no retorno o comando que o regenera, que quem orquestra roda.

Pare aí. A implementação do `integration`, do `board` e do `run` vem depois dos testes do qa.

## Manifestos deste passo

Só para este passo, os `build.gradle` que a seção 6 lista (`packages/machine-client`, `board/consumer`, `integration`, `integration/consumer` e, se preciso, `run/worker`) são seus, para o código compilar. Os arquivos de trava (`gradle.lockfile`) ficam com quem orquestra: liste no retorno os projetos que mudaram de dependência. Dependência nova só entre as que o repositório já usa, na mesma forma do `task/build.gradle`.

## Conferência

Não rode Gradle: quem orquestra roda `testClasses` e o `spotlessApply`. Releia cada assinatura contra quem a chama, para compilar na primeira vez: procure todos os `new <Classe>(` e todas as implementações de cada porta que mudou, inclusive em `src/test` e `testFixtures`. Porta existente que ganha método quebra os falsos dos testes: para cada uma, use um método `default` que lança `UnsupportedOperationException` até o qa migrar, e liste-as no retorno.

## Retorno

`../retornos/backend-1-0.md`, com o que `regras-comuns.md` pede.
