# Retorno: documentação do pacote 2 (arquiteto)

30/12/2026, worktree `GH-353`. Só documentação. A fonte é o código, lido por partes, e não o desenho. Nada foi provado no Floci, e nenhum código Java, Go ou TypeScript foi compilado ou testado por mim.

## Arquivos alterados

- `docs/adr/0032-outbox-eventos-e-idempotencia.md`: adendo novo (chave no `process`, `run` e `task`) e correção de duas frases do adendo do `access` que ficaram falsas (lista `PENDING` e `process` fora da lib).
- `docs/adr/0039-modelagem-simulacao-e-publicacao-de-processos.md`: adendo (histórico, volta a uma revisão, conjuntos de exemplo).
- `docs/guides/backoffice-api.md`: rotas novas do `process`, os três avisos do navegador, o teste a seco do `board` e o `process` simulado do e2e.
- `docs/guides/permissoes-por-rota.md`: sete rotas novas do `process` e a chave em quatro rotas do `run` e do `task`. As tabelas foram realinhadas, por isso o diff é grande.
- `docs/guides/observabilidade-de-recurso-novo.md`: "Lacunas da base" reescrita e um item em "O que não foi conferido".
- `apps/backend/process/README.md`: rotas, chave, conjuntos de exemplo, erros, logs e medidas, dados e portas.
- `apps/backend/run/README.md`: chave em criar plano, trocar mapa e cancelar lote; item do recibo.
- `apps/backend/task/README.md` e `AGENTS.md`: conferência de campo com chave e `ConcealedRequest`; item do recibo.
- `apps/backend/backoffice-bff/README.md`: rotas novas do `process`, chave na ida e os avisos de medida.

Índices (`docs/README.md`, `docs/adr/README.md`): sem mudança, porque não entrou documento novo e os títulos seguem válidos.

## Decisões

1. **Onde registrar a chave.** Opções: a) editar o adendo do `access`; b) adendo novo no ADR 0032; c) ADR novo. Escolhida: b, mais a correção das duas frases falsas do adendo anterior. A decisão cabe no 0032, e o ADR descreve o estado atual (rule `process-enforcement`).
2. **ADR do rascunho.** Opções: a) 0030; b) 0039; c) ADR novo. Escolhida: b, que decide as revisões imutáveis (linha 21) e a simulação.
3. **ADRs 0049 (migração) e 0054 (conferência de campo).** Opções: emendar ou não. Escolhida: não editei; a regra da chave fica no 0032. Não os reli procurando frase falsa: **não conferido**.
4. **Guia de permissões.** Não estava no pedido. Opções: deixar ou atualizar. Escolhida: atualizar, porque ele se declara matriz de todas as operações.
5. **Teste a seco do `board`.** O guia dizia que ele levava a chave na ida. O painel ainda a envia (`automation-api.ts:237`), mas o serviço não a exige. Opções: a) tirar a menção; b) dizer que o serviço não a exige. Escolhida: b.
6. **`AGENTS.md`.** Só o do `task` ganhou regra (`ConcealedRequest`, pedido no item 3). O `process` e o `run` não têm regra própria nova, e o BFF não tem `AGENTS.md`.
7. **Tabela de rotas do `task`.** As linhas de arquivos e de conferência de campo já tinham três células numa tabela de quatro colunas. Não completei a coluna "Erros": é anterior a este pacote.

## Checagens

- `check-instructions`, `check-floci-only` e `check-legacy-name`: ok.
- `biome format` (só leitura, e `--write` só no README do `task` e no ADR 0039, que são meus): os arquivos que editei passam.

## Para quem orquestra

1. **`check-idempotency` reprova 5 rotas**: o `test-runs` do `board`; `cancellations`, `POST migration-plans` e `PATCH migration-plans/{planId}` do `run`; e `field-checks` do `task`. A causa provável é o `openapi.yaml` versionado dos três serviços, que só o build grava. Rodar `pnpm nx build board`, `run` e `task` e conferir de novo. **Não conferido** se o build resolve.
2. **`docs/guides/observabilidade-local.md`** (feito por outro) reprova no `biome format`, nas linhas da tabela de alertas de autorização.
3. **Fora do meu escopo**: `packages/idempotency/README.md` pode precisar citar o `ConcealedRequest` (não li o arquivo inteiro); README do `board` (dispensa do teste a seco, não conferido); README do painel (frontend).
4. **Gancho recusou um comando meu**: um `grep -rn` com `--include=*.java` sem aspas (procurava `RESERVATION_LIFETIME` e o uso da lib). Não repeti aquele comando. Depois li o prazo na porta `FieldCheckReceipts.java:21` (30 s), com outra busca sem padrão de arquivo.

## Não conferido

- Se os demais serviços que usam a cópia própria da chave mudaram: a frase "as demais gravações mantêm o código de cada serviço" não foi conferida serviço a serviço.
- Gráficos, alertas e consultas do Grafana: dependem do Floci.
- Os retornos de qa e de devops foram lidos só por busca de termos, e não por inteiro.
