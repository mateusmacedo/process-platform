---
paths:
  - "biome.json"
  - "lefthook.yml"
  - "commitlint.config.mjs"
  - "nx.json"
  - "package.json"
  - "pnpm-workspace.yaml"
  - "renovate.json"
  - "tsconfig*.json"
  - ".github/**"
---

# CI e qualidade

Os arquivos executáveis (`package.json`, `nx.json`, `lefthook.yml`, `commitlint.config.mjs`, `.github/workflows/*.yml`) prevalecem sobre esta prosa. Em dúvida, leia o arquivo. Commits, branch, hooks, pinning de actions, catálogo do pnpm e a política de CI estão no `AGENTS.md` da raiz ("Git", "Comandos de validação" e "CI e dependências").

## Ferramentas

| Categoria         | Ferramenta                                                                                                    |
| ----------------- | ------------------------------------------------------------------------------------------------------------- |
| Lint e formatação | **Biome** em tudo (`biome.json`). Não existe Prettier.                                                        |
| Lint do Nx        | ESLint só com `@nx/enforce-module-boundaries` (target `lint` inferido)                                        |
| Tipos             | TypeScript estrito (`typecheck`); no painel, o `typecheck` confere também os testes (`tsconfig.spec.json`)    |
| Testes unitários  | Vitest, o único runner de TypeScript                                                                          |
| E2E               | Playwright (`backoffice-e2e`), Chromium por padrão                                                            |
| Go                | `go test` e `go build` pelos targets do Nx; `gofmt -l .` e `go vet ./...` na pasta do serviço (não há target) |
| Instruções de IA  | `node tools/ai/check-instructions.mjs` ([ADR 0012](../../docs/adr/0012-instrucoes-de-ia-por-projeto.md))      |
| Nada no host      | `node tools/ai/check-floci-only.mjs` (rule [`floci-only`](./floci-only.md))                                   |
| Nome do projeto   | `node tools/ai/check-legacy-name.mjs`: o nome do template de origem só aparece ao contar a origem             |
| Gerenciador       | pnpm 11; tarefas sempre pelo Nx (`pnpm nx ...`), nunca a ferramenta por baixo                                 |

## Rápido por padrão, completo no release

| Onde                 | O que roda                                                                                                                    |
| -------------------- | ----------------------------------------------------------------------------------------------------------------------------- |
| `pre-commit`         | `biome check --write --staged` nos arquivos do commit                                                                         |
| `commit-msg`         | `commitlint` (Conventional Commits em inglês)                                                                                 |
| `pre-push`           | `nx affected -t lint typecheck` (os testes rodam na esteira do PR, desde o rascunho)                                          |
| `ci.yml` (PR, inclusive em rascunho, e main) | `biome ci` (no PR, só nos alterados), `nx sync:check`, `nx affected -t lint typecheck test build fmt validate spotlessCheck`, com cobertura, em três grupos paralelos resumidos no `Checks`; e2e no Chromium, contra a imagem do painel, se afetado; e a `Análise` do SonarQube Cloud, com gate obrigatório, que lê a cobertura do `Checks` sem testar nem compilar (ADR 0015). Na main, o que o PR já verificou não roda de novo |
| `release.yml`        | tudo, com coverage e e2e em todos os browsers                                                                                 |

- **OBRIGATÓRIO**: achado do Sonar é corrigido na causa. Nunca marque falso positivo ou "aceito", nunca desligue, suprima (`NOSONAR`) nem exclua regra ou arquivo para esconder um achado ([ADR 0015](../../docs/adr/0015-metas-de-qualidade-e-gate-obrigatorio.md)). São duas exceções, decididas pelo mantenedor e registradas no ADR. A primeira é a `docker:S8431`, que contradiz o `tag@digest` da rule `security`: como o plano gratuito não aplica perfil de qualidade próprio, os achados dessa regra são marcados como aceitos, com um comentário que cita o ADR. A segunda é um achado só, o `terraform:S6258` da distribuição do módulo `edge-distribution`: a regra não conhece a entrega v2 do registro do CloudFront.

- Use `nx affected` no dia a dia. `nx run-many` é para o release e para validar uma mudança que toca a configuração do workspace.
- Terraform: os `infra-local-*` têm `fmt`, `validate`, `lint` (tflint com o `.tflint.hcl` da raiz) e `test` (o `terraform test` dos módulos que cada env usa), com cache, e entram no `nx affected` como os outros projetos; pedem `terraform` e `tflint` na máquina. `init`, `plan`, `apply`, `destroy` e `smoke` não usam cache ([`infra/terraform`](../../infra/terraform/README.md), [ADR 0011](../../docs/adr/0011-estrutura-profissional-do-terraform.md)).
- Cobertura só quando pedida (`VITEST_COVERAGE=1` ou `pnpm check:full`); com ela ligada, cada projeto reprova abaixo de 90% em linhas ou ramos (rule `testing-conventions`).
