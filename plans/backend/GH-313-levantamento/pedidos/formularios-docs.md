# Pedido: documentos dos formulários (passo F do pacote 3, #352)

Leia antes: `regras-comuns.md` desta pasta (se existir), `../desenho-pacote-3.md` e os retornos `../retornos/formularios-*.md`. As entradas 94 a 100 do `../../GH-313-relatorio-de-decisoes.md` valem sobre o desenho. **O código em vigor vale sobre todos eles**: confira cada afirmação no código e cite `arquivo:linha` no retorno, não no documento.

## O que mudou no produto

- O grupo que se repete aceita texto longo, lista e arquivo, campo que aparece conforme outro e conferência por API; o erro aponta a linha e a célula.
- A conferência do lote pergunta cada valor distinto uma vez, até 50 valores; o grupo tem limite de 100 KiB.
- O cliente da conferência virou a lib `packages/field-check-client`, usada pelo `task` e pelo `run`; o `run` ganhou cliente de máquina próprio.
- A exceção no incidente: concluir com um valor recusado ou sem resposta pede a permissão `executions:override-check` e uma justificativa de 10 a 500 caracteres. Só na resolução do incidente, e não na tarefa.
- O que passou sem conferência fica marcado no dado da etapa, também na célula e na soma das voltas do "para cada".

## Seus arquivos (só estes)

- `docs/adr/0019*.md`, `0033*.md`, `0034*.md`, `0053*.md`, `0054*.md`: o ADR descreve a decisão em vigor. Ajuste só o que mudou, no lugar em que o assunto já está. Nada de seção "histórico".
- `docs/architecture/overview.md`, `docs/guides/permissoes-por-rota.md`, `docs/guides/observabilidade-de-recurso-novo.md`, `docs/guides/observabilidade-local.md` e `docs/guides/ordem-de-implantacao.md`: só se citam o que mudou.
- `apps/backend/run/README.md`, `apps/backend/task/README.md`, `apps/backend/process/README.md`, `packages/process-graph/README.md`, `packages/field-check-client/README.md`, e `docs/README.md` ou o quadro de pastas do `README.md` da raiz se listam as libs.
- `apps/backend/activity-worker/project.json`: só o alvo `smoke`, no formato do alvo `smoke` de `apps/backend/integration/project.json`, com `bash {projectRoot}/scripts/smoke-check-batch.sh` e uma `description` em PT-BR. Confira que o README do projeto cita esse alvo.

## Regras

- PT-BR com acentos, frases curtas, sem travessão, sem citar arquivo de `plans/` em documento. Nada de menção a ferramenta que escreve texto.
- Diga também o limite que quem opera precisa conhecer: conexão com taxa por minuto menor que os valores do lote responde sempre `429`; o papel `Administrador` de espaço que já existe não ganha a permissão nova sozinho; depois do primeiro incidente com exceção, a versão anterior do `run` não lê o registro.
- Validação permitida: `pnpm biome check <arquivo>` e `node tools/ai/check-instructions.mjs`, `check-floci-only.mjs` e `check-legacy-name.mjs`. Nada de `nx`, Gradle, build ou testes. Sem commit, sem `git add`, sem subagente.
- Não toque em nenhum outro arquivo: o agente de testes das telas trabalha em `apps/frontend/`.
- Encerre só com o retorno gravado em `../retornos/formularios-docs.md`: arquivos alterados, o que mudou em cada um, as divergências achadas entre documento e código e o que ficou de fora.
