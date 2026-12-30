# Regras comuns do time (GH-313)

- Pasta de trabalho: `/home/mateus/work/Projects/estudos/playground/.claude/worktrees/GH-322`. Todo comando do Bash começa com `cd` absoluto para ela. Nunca editar o checkout principal nem outra worktree.
- Ler antes: o `AGENTS.md` da raiz e o do escopo, as rules que eles citam, `plans/backend/GH-313-antes-da-operacao-assistida.md` (pacote 1) e as issues #322 e #334 (`gh issue view <n> -R mateusmacedo/process-platform`).
- Escopo de escrita, sem exceção:
  - **arquiteto**: `plans/backend/GH-313-levantamento/` e, quando o pedido disser, `docs/`.
  - **backend**: `apps/backend/**` e `packages/**`, menos os diretórios de teste, `scripts/` e os manifestos.
  - **frontend**: `apps/frontend/backoffice/**`, menos os testes.
  - **qa**: os testes: `src/test/`, `src/testFixtures/`, `*_test.go`, `*.spec.*` e `apps/frontend/backoffice-e2e/`.
  - **devops**: `infra/**`, `tools/**` com os testes próprios, `.github/**`, `scripts/` dos serviços, `serverless.yml`, Dockerfile e compose.
- Precisa de mudança fora do seu escopo: não edite. Escreva no retorno o arquivo, a mudança e o motivo.
- Proibido: `git commit`, `git push`, `git stash`, trocar de branch, abrir subagente, `activate_project` do Serena, `--no-verify`, `rm` (usar `trash`), subir ou parar container, aplicar Terraform e implantar serviço.
- Validação: só a leve, pelo `~/.claude/bin/heavy-run`: `go test` de um serviço ou um arquivo do Vitest. `terraform fmt`, `validate` e `test` podem rodar direto. Gradle, `nx`, `tsc` e suíte inteira são de quem orquestra: diga no retorno o que rodar.
- Fato leva a fonte (`arquivo:linha`). O que não foi conferido é dito como "não conferido". Nada deduzido.
- Comentário só para o porquê, acima da declaração, nunca dentro do corpo. Código em inglês; texto de tela e documentos em PT-BR, com acentuação.
- Todo recurso novo nasce com log, medida ou trace, com teste (rule `observability-delivery`).
- Comando do zsh: padrão com `*` ou `?` entre aspas.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.
- Retorno: arquivo em `plans/backend/GH-313-levantamento/retornos/<papel>-<passo>.md`, com os arquivos alterados, cada decisão (opções, escolhida, porquê e fonte), o que não foi testado e o que depende de outro papel. A mensagem final traz até 40 linhas, com o caminho desse arquivo.
