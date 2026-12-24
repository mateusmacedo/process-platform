# Retorno: GH-179, núcleo, D14 + D24 (falha de atividade na filha)

Base: `packages/process-graph`. Sem commit, sem gradle, sem nx, sem teste rodado.

## Arquivos alterados

- `src/main/java/dev/processplatform/process/graph/domain/model/CaughtByCaller.java` (novo)
- `.../domain/model/RunLevel.java`
- `.../domain/model/RunErrors.java` (`activityFailed`)
- `.../domain/model/RunHandlers.java` (novo `reachable`)
- `README.md` (item "Sem captura" da propagação de erro)
- `src/test/java/.../domain/model/CaughtByCallerTest.java` (novo)
- `src/test/java/.../domain/model/InterpreterErrorsTest.java`
- `src/test/java/.../conformance/ErrorCases.java`

## Assinaturas finais

- `public record CaughtByCaller(boolean anyCode, List<String> codes)`
- `public static final CaughtByCaller CaughtByCaller.NONE`
- `public boolean catches(String code)`
- `public static CaughtByCaller around(RunLevel plan, String stepRef)`
- `public record RunLevel(String startId, List<RunStep> steps, Semantics semantics, boolean called, CaughtByCaller caughtByCaller)`
- Construtores mantidos: 3 argumentos e 4 argumentos (`..., boolean called`).
- `public RunLevel asCalled()` (igual a `asCalled(CaughtByCaller.NONE)`) e `public RunLevel asCalled(CaughtByCaller caught)`

## Para o lado do worker

`CaughtByCaller.around(planoDaMãe, refDaAtividadeDeChamada)` já soma o resumo do próprio plano da mãe (caso da neta). A filha usa `plan.asCalled(resumo)` no lugar de `plan.asCalled()` (`apps/backend/run/worker/.../InterpreterWorkflow.java:719-721`). Onde o plano for recompilado (migração, retomada), o resumo precisa ser aplicado de novo.

## Decisões

1. Ordem estável dos códigos. Opções: ordem de chegada; ordem crescente. Escolhida: crescente (`distinct().sorted()`), porque não depende da ordem das bordas no desenho.
2. `codes` e `caughtByCaller` nulos viram vazio e `NONE`. Opções: rejeitar; tolerar. Escolhida: tolerar, porque o `RunLevel` não tinha o campo antes e um valor serializado sem ele deve continuar legível. Sem anotação Jackson, como `RunState.java`.
3. Onde fica o percurso de `around`. Opções: laço no `CaughtByCaller`; `RunHandlers.reachable` reusando `ownerOf`. Escolhida: a segunda, para o percurso ficar junto de `find`.
4. `activityFailed` mantém `called()` além de `catches`, como o contrato pede.
5. Caso de conformidade para o requisito `08:08-067` (`requirements.tsv:357`), que não tinha caso. Opções: não criar; criar em `ErrorCases`. Escolhida: criar. O caso prova a parte de erros do requisito; a de escalação não está nele.
6. README atualizado, porque a linha 35 descrevia o comportamento antigo (`.agents/rules/process-enforcement.md`, documentação na mesma entrega).

## Testes

Novos: 3 em `InterpreterErrorsTest` além do renomeado (captura qualquer erro; não captura o código; `asCalled()` sem resumo), 7 em `CaughtByCallerTest`, 1 caso em `ErrorCases`.

Ajustado: `anUncaughtFailureOfACalledRunGoesUpToo` virou `aFailureTheCallerCatchesByCodeEndsTheCalledRunAndGoesUp`, com o resumo que captura `STOCK_CODE`. O teste antigo afirmava que a falha subia com `asCalled()` sem captura, que é o comportamento corrigido. `anUncaughtErrorOfACalledRunEndsItAndGoesUp` (evento de Fim) não mudou.

## Não conferido

- Compilação, testes, Spotless e cobertura.
- A serialização do `RunLevel` pelo conversor do Temporal com o campo novo.
- O uso no worker (`apps/backend/run`), que é de outro agente.
