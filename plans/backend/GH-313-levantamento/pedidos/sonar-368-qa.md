# Pedido ao qa: achados do Sonar nos testes do PR #368

Leia antes `regras-comuns.md`, `../retornos/sonar-qa-322.md` (como os do PR anterior foram corrigidos) e `sonar-368-lista.md` (só os de `src/test`, `testFixtures` e `*.spec.*`; os de produção em Java já foram corrigidos).

- `S2699` (75): o teste ganha a verificação do que ele diz provar, no próprio corpo. O auxiliar que hoje afirma sozinho passa a devolver o que observou, e o teste afirma. Cada um continua falhando com a mesma sabotagem de antes: diga qual, por arquivo.
- `S5778`: só a chamada que falha dentro do `assertThrows`.
- `S2925` em `FailingAccessServer`: resposta que nunca chega sem `Thread.sleep` (uma trava que o fechamento do servidor solta).
- `S1172` em `InMemoryGroups`: se o parâmetro faz parte do contrato da porta, o fake passa a usá-lo como o real usa (conferir a revisão lida), e não a ignorá-lo.
- Os demais, na causa. Nada de marcar, suprimir ou trocar por afirmação sempre verdadeira.

Seus arquivos: os citados na lista que sejam de teste, menos `workspace-access.spec.ts` e `workspace-switch.spec.ts`. O Vitest, um arquivo por vez, pelo `~/.claude/bin/heavy-run`. Retorno: `../retornos/sonar-368-qa.md`.
