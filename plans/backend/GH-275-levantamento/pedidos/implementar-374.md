# Pedido: implementar as correções da #374

Worktree `.claude/worktrees/GH-275`, branch `fix/GH-374-final-check-findings`. As decisões estão nas entradas 162 a 164 do relatório da GH-275; o desenho de cada parte e o parecer do conferente, em `retornos/achados-<parte>.md`.

## Regras comuns

- Cada agente edita só a sua lista de arquivos. Precisa de outro? Para, diz qual e por quê, e espera. WHY: outros agentes escrevem ao mesmo tempo na mesma pasta.
- Teste primeiro: escreva o teste, veja-o falhar pelo motivo certo, e só então o código.
- Pode rodar um arquivo do Vitest por vez, pelo `~/.claude/bin/heavy-run`. Proibido: Gradle, `nx`, `tsc`, build, e2e, Docker, AWS, commit, push e subagente. WHY: a memória está no limite e só quem orquestra roda o pesado. Compilar ou testar por outro caminho vale como não rodado.
- Convenções: `AGENTS.md` do escopo, código em inglês, comentário só do porquê e acima da declaração, nada fora do pedido.
- Retorno: arquivos alterados, testes escritos com a falha vista antes e o resultado depois, decisões com opções, e o que não foi testado.

## Parte "explicar" (entrada 162)

- Desenho: `retornos/achados-explicar.md`, opção A, com os problemas do conferente resolvidos.
- Textos que valem também para leitura parcial: "A leitura da execução não se completou.", "A leitura da definição do processo não se completou." e "A leitura das tarefas não se completou.".
- Só edita: `apps/backend/assistance/core/src/**`, `apps/backend/assistance/src/**`, `apps/backend/assistance/openapi/openapi.yaml`, `apps/backend/assistance/README.md`, no painel `src/shared/api/explanation-*` e `src/app/(painel)/quadro/details/path-explanation*`, e no e2e o simulado e o teste de "Explicar caminho" (`process-card-explanation`), se o contrato os tocar.
- O `openapi.yaml` é gerado pelo build: escreva a mudança esperada à mão, e quem orquestra regrava e compara.

## Parte "floci" (entrada 163)

- Desenho: `retornos/achados-floci.md`, opção 1, com os seis pontos do conselho do conferente. Conferido depois por quem orquestra: as órfãs existem (12 por religada), a API do emulador recusa apagá-las, e a imagem do Floci não tem `grep`.
- Só edita: `infra/local/**` e, se um guia citar o alvo `up`, o trecho dele em `docs/onboarding/`.
- Teste com Vitest em `infra/local`, com o alvo `test` do projeto pelo padrão do repositório. Dependência só do catálogo já existente; se faltar, pare e diga.

## Parte "avaliacao" (entrada 166, issue #277)

- Desenho: `desenho-adaptadores.md`, seções 4.1 a 4.3. Leia também `docs/guides/fornecedor-de-inferencia.md` e as entradas 25, 66 e 81 a 86 do relatório.
- Entrega: os casos que faltam dos grupos B, F, X, A e N e os de "Ajudar a preencher"; `EvaluationCasesTest` no determinístico; `ModelEvaluation` com `@Tag("paid")`, fora do `test`, executada só por `:assistance-consumer:evaluateModels` com `ASSISTANCE_EVALUATION=paid`; o livro-caixa com reserva antes de cada volta e teto de 20.000.000 micros; a tabela de saída por modelo.
- Modelos: `claude-sonnet-5-6` e `gpt-6.2-sol`. Preços e parâmetros vêm da configuração, com a fonte já citada no guia.
- A chave é lida pelo próprio programa, do Secrets Manager do Floci, pela mesma classe da aplicação. Nunca aparece em argumento, log, exceção, relatório ou arquivo. O agente não lê segredo nenhum.
- Só dado sintético. O texto gerado fica num diretório que o git ignora.
- O livro-caixa ausente, ilegível ou travado recusa a rodada: na dúvida, não gasta. O teto tem teste próprio: volta que passaria do teto não é enviada, e volta sem fim conta pelo máximo.
- Permite escolher casos, modelo e repetições por variável, para a primeira chamada ser de um caso só.
- Só edita: `apps/backend/assistance/consumer/src/test/**`, `apps/backend/assistance/consumer/build.gradle` e o trecho da avaliação no guia do fornecedor. Falta algo no código de produção? Para e diz.

## Parte "previa" (entrada 164)

- Desenho: `retornos/achados-previa.md`. O conferente não terminou; por isso, antes de escrever, confira você mesmo os riscos que o desenho lista.
- Só edita: no painel, `src/app/(painel)/processos/description/**` e `src/app/(painel)/processos/process-canvas.tsx`; no e2e, `src/process-description*.spec.ts` e o apoio `src/support/process-description/`.
- Entra também o achado ligado: "Saíram da proposta" só aparece com a geração terminada.
- Teste existente só muda se a regra que ele prova mudou com a entrada 164, e o retorno diz qual e por quê. A garantia de que nada se move durante a chegada continua com teste.
- A proposta retida entre rodadas nunca pode ser aplicada: teste próprio.

## Parte "explicar", segunda rodada (entrada 168)

- Corrige os quatro achados da revisão, com teste para cada um: a ordem estável das fontes sem resposta, provada com a falha chegando na ordem contrária; `cancelled` sem aviso de falha quando a fonte foi lida em parte; a falha ao interpretar a resposta do dono (`graphOf`, `runOf`, `factOf`, `taskOf`) com a linha do motivo; e a linha de falha provada também para tarefas e definição.
- Acerta também a tabela de códigos de `desenho-ajuda-e-piloto.md` (uma `source_unavailable` por fonte) e confere, pelo `AGENTS.md` do `assistance`, se o painel do Grafana e a lista do teste do `observability-stack` precisam da linha nova; se precisarem, inclui.
- Lista de arquivos: a da parte "explicar", mais esses.
