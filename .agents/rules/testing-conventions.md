---
paths:
  - "**/*.spec.ts"
  - "**/*.spec.tsx"
  - "**/*_test.go"
  - "**/vitest.config.*"
  - "**/playwright.config.*"
---

# Convenções de teste

Vale para todo teste do repositório. O específico de cada stack está no escopo dela: Go na rule `services-go` e Java na `services-java` (ambas em `apps/backend`), componentes React no `AGENTS.md` do backoffice e Playwright no `AGENTS.md` do `backoffice-e2e`.

## Stack

| Alvo                  | Ferramenta                                                                                   |
| --------------------- | -------------------------------------------------------------------------------------------- |
| TypeScript (unitário) | **Vitest**, o único runner: use `vi.fn`, `vi.spyOn` e `vi.stubEnv`, sem APIs de outro runner |
| Integração com AWS    | Contra o **Floci** (`http://localhost:4566`). Nunca outro emulador                           |

Rode pelo Nx: `pnpm nx test <projeto>` ou `pnpm nx affected -t test`. Cobertura só quando pedida (`VITEST_COVERAGE=1`).

## Cobertura mínima

**OBRIGATÓRIO**: todo projeto fica **acima de 90%** em linhas e em ramos, sem excluir código do projeto para subir o número.

| Stack      | Onde a meta é cobrada                                                                                                             |
| ---------- | --------------------------------------------------------------------------------------------------------------------------------- |
| TypeScript | `thresholds: { lines: 90.01, branches: 90.01 }` no `vitest.config.mts`, com `coverage.include` de todos os fontes do projeto      |
| Java       | `jacocoTestCoverageVerification` (linhas e ramos acima de 0,9) junto do `test` com `-Pcoverage`                                   |
| Go         | o `tools/ci/check-go-coverage.sh`, no job `Checks`, reprova o total de statements do `coverage.out` abaixo da meta (o Sonar não mede ramos em Go) |

Projeto novo nasce com a meta configurada. Sem `coverage.include`, o Vitest só mede o que os testes carregam, e o Sonar conta o resto como 0%.

## O que testar onde

| Categoria  | Alvo                                                        | Observação                                          |
| ---------- | ----------------------------------------------------------- | --------------------------------------------------- |
| Unitário   | Núcleo (`internal/core`, `core/` do Java), funções puras    | Sem runtime nem AWS: é a razão de o núcleo ser puro |
| Entrypoint | Tradução evento ou requisição para o caso de uso e de volta | Evento mínimo, asserção no status e no corpo        |

Mock apenas na **porta** (fronteira do núcleo), preferindo um fake simples. Não faça mock do que você está testando.

## Nomes e organização

- `describe` nomeia o sujeito (`'sayHello'`, `'entrypoint Lambda'`); `it` descreve o comportamento no presente, em PT-BR (`'traduz o evento do HTTP API em resposta JSON'`). Confira 2 ou 3 testes vizinhos antes de criar.
- Sem pasta `tests/` espelhada: o teste fica ao lado do código.
- Organize em Arrange, Act, Assert. Um comportamento por teste.

## Determinismo

- Teste não depende de relógio, rede, ordem de execução nem de estado de outro teste. Fixe o tempo e injete o que varia.
- Variável de ambiente em teste TypeScript: `vi.stubEnv`.
- Teste de integração com o Floci fica separado (arquivo dedicado) para não entrar no `affected` padrão.
- Teste instável se **investiga**: não marque `skip` nem aumente timeout para esconder condição de corrida.
- Relógio falso em teste com jsdom: troque só o que o teste precisa, com `vi.useFakeTimers({ toFake: [...] })`. O jsdom roda o `requestAnimationFrame` e o acerto de foco num `setInterval` global: se esse intervalo nasce com o relógio falso inteiro ligado, morre quando o relógio real volta, e os testes seguintes do arquivo esperam um quadro que não vem. **MOTIVO**: em 25/12/2026, três testes de `print-dialog.spec.tsx` falharam assim, de forma intermitente, na análise da `main`.

## Regra dura

Além de não alterar teste só para fazê-lo passar (`AGENTS.md` da raiz): não apague teste que falha.
