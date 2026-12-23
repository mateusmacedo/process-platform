---
paths:
  - "apps/**"
  - "tools/**"
  - "packages/**"
  - "infra/**"
---

# Processo e qualidade

Orientações que valem para qualquer alteração de código. Convenções gerais, níveis (OBRIGATÓRIO, RECOMENDADO, OPCIONAL), roadmap, comandos e a validação obrigatória estão no `AGENTS.md` da raiz.

## Antes de escrever

- **OBRIGATÓRIO: não reinvente a roda.** Antes de escrever uma solução, procure nesta ordem e use a primeira que servir:
  1. o que o repositório já tem (`rg`, `pnpm nx show projects`, `pnpm nx show project <nome> --json`);
  2. a biblioteca padrão da linguagem;
  3. uma biblioteca, pacote ou extensão madura.

  Código próprio só para o que nenhum deles cobre, e do menor tamanho possível.
- **OBRIGATÓRIO: o que o repositório não oferece, pesquise e apresente.** Antes de adotar uma biblioteca ou ferramenta nova, apresente as opções maduras, bem mantidas e reconhecidas pela comunidade, com a evidência conferida (quem mantém, data da última publicação, versão), a recomendação e a alternativa, e espere a escolha.
- **OBRIGATÓRIO: desacople por porta e adaptador.** Biblioteca de terceiros, SDK e serviço externo entram pelo adaptador, atrás de uma porta do núcleo escrita na língua do domínio. O núcleo não importa a biblioteca, e trocá-la muda só o adaptador.
- Decisão de arquitetura (runtime, dono de um recurso, camada, nova ferramenta de base) vai para um ADR em `docs/adr/`, no modelo de `docs/adr/TEMPLATE.md`, junto com a mudança. Número de quatro dígitos, nunca reutilizado.
- Refatoração ampla (vários projetos ou camadas): alinhe o escopo com o usuário e liste os arquivos afetados antes de começar. Use `pnpm nx show projects --affected` para ver o raio de impacto.

## Mudança que cruza fronteira

- Serviço que precisa de recurso de dono Terraform muda **dois lugares no mesmo PR**: o módulo e o `serverless.yml` que lê o parâmetro SSM. No ambiente local, o Terraform publica a plataforma (L1), os dados de serviço (L2: as tabelas dos serviços, os buckets do `board` e do `process`, o barramento de domínio e as filas de entrada) e os serviços de container (L4); a fila, a tabela de exemplo e o bucket compartilhados de exemplo ainda vêm do seed do `infra/local`, que então é o segundo lugar. O SSM é o contrato.
- Parâmetro novo segue `/process-platform/<stage>/<região>/<domínio>/<recurso>/<atributo>`.
- Ao mudar convenção, estrutura ou comando, atualize na mesma entrega a documentação que a descreve (`docs/`, `README.md` do projeto, o `AGENTS.md` do escopo certo), **inclusive os ADRs que citam o que mudou**: ADR descreve a decisão em vigor e o estado atual, e não um registro histórico ([índice dos ADRs](../../docs/adr/README.md)).

## Validação conforme o que mudou

Além do que o `AGENTS.md` da raiz exige ao fim de toda tarefa:

1. `pnpm nx sync:check` se mexeu em `tsconfig`, referências ou dependências entre projetos;
2. `bash tools/lint-actions.sh` se mexeu em `.github/`;
3. `pnpm nx validate infra-local` se mexeu em `infra/local`;
4. `node tools/ai/check-instructions.mjs` se mexeu em `AGENTS.md`, `CLAUDE.md`, `.agents/` ou `.claude/`.
5. `node tools/ai/check-floci-only.mjs` se mexeu em alvo do Nx, script, guia, rule ou skill (rule `floci-only`).
6. `node tools/ai/check-legacy-name.mjs` se criou nome de recurso, pacote, imagem ou parâmetro: o projeto se chama `process-platform` (pacote Java `dev.processplatform`).

## Nada em paralelo

**OBRIGATÓRIO** para o agente: na máquina, testes, lint, typecheck, build e e2e **nunca rodam ao mesmo tempo**. Um termina, o próximo começa. A validação leve, que não entra na trava, está na rule `agent-orchestration`; o que roda na máquina e o que fica para o CI, na rule `local-ci-first`.

- Um target por chamada do Nx: `pnpm nx affected -t lint`, depois `-t typecheck`. Nada de `-t lint typecheck test build` numa chamada só, porque o Nx roda os targets juntos.

Motivo: com o build rodando junto, os testes de interface do painel estouram o limite de 5 s por disputa de CPU. A falha não é do teste nem do código.

Com vários agentes, a validação segue a rule `agent-orchestration`.
