# Teste a frio da retomada pela nota (24/12/2026, 17:00 a 17:06)

Teste a frio, parte 1 de 2 (entendimento e conferência). Resultado: a nota basta para retomar, com ressalvas.

O teste foi feito entre 16:58 e 17:01, com uma conferência final às 17:06. O estado mudou nesse intervalo, porque a sessão jarvis original continuou trabalhando.

## (a) O que entendi

1. Sou a jarvis, entrega 13 (paleta BPMN completa e executável, milestone 23, issue #151), partes 1 a 5. A friday tem as partes 8, 9 e 15 e o primeiro passo da 10 e da 14.
2. O pacote 1 (#179 erros, #180 escalações, #181 sinais, #226 continuidade) está na worktree GH-179, sem PR.
3. O Java está pronto, com commit e testado. Falta o trabalho de tela de um agente interrompido, sem commit.
4. O PR só abre depois da auditoria de observabilidade, que depende de um mapa que a friday ainda não escreveu.
5. O PR #227 da friday pode entrar antes; no rebase, ficam os dois blocos do relatório.
6. O ambiente local está parado e só volta na conferência final. Tarefa pesada só pela trava e com a carga baixa.
7. Commit, envio, PR e merge estão autorizados.

## (b) Conferência do estado

| Item                                           | O que o bloco diz                                   | O que o comando mostrou                                                                | Resultado                    |
| ---------------------------------------------- | --------------------------------------------------- | -------------------------------------------------------------------------------------- | ---------------------------- |
| Worktree e branch                              | GH-179, `feat/GH-179-bpmn-errors`                   | `git worktree list`: igual                                                             | Confere                      |
| Último commit local                            | `6cef21b2a`                                         | `git log`: igual                                                                       | Confere                      |
| Último commit enviado                          | `cb34e0390`, 16:33                                  | `git log -1 '@{u}'`: igual às 16:58 (commit das 16:32:45); às 17:00 já era `6cef21b2a` | Conferia, venceu às 17:00    |
| Commits não enviados                           | De `9dfaa7e82` a `6cef21b2a`                        | `git rev-list --count '@{u}..HEAD'`: 7 às 16:58, 0 às 17:00                            | Conferia, venceu às 17:00    |
| `main`                                         | `8adf06af9`                                         | `git rev-parse origin/main`: igual; a branch tem 62 commits sobre ela                  | Confere                      |
| Sem commit                                     | 47 arquivos no `backoffice` e 9 no `backoffice-e2e` | `git status --short -uall`: 47 e 9; às 17:06, 49, 9 e o relatório de decisões          | Conferia, venceu             |
| Tela                                           | "Pode não compilar"                                 | `tsc-179d.log`, das 16:59: `PAINEL_FIM 0` e `E2E_FIM 0`                                | Não confere: os tipos passam |
| Testes Java                                    | 71, 413, 169, 206 e 377, sem falha                  | Soma dos XML de `build/test-results/test`: igual                                       | Confere                      |
| Retorno e contrato da escuta                   | Em `13-levantamento/retornos/`                      | `ls`: os dois existem, só na GH-179                                                    | Confere                      |
| Rule `session-continuity` e `session-note.mjs` | Citados sem dizer onde                              | Existem na GH-179; não existem no checkout principal nem na GH-224                     | Confere em parte             |
| Plano, relatório e desenho da parte 1          | Existem                                             | Existem na GH-179; última entrada do relatório às 16:57                                | Confere                      |
| Mapa de observabilidade                        | A friday vai escrever                               | Não existe em nenhuma das três cópias que olhei (principal, GH-179, GH-224)            | Confere (pendente)           |
| Rule `observability-delivery`                  | É da friday                                         | Apareceu na GH-224 às 17:00, sem commit                                                | Confere                      |
| Amostra de teste, linha 187                    | Trocar para `confirm, retry, fail`                  | Estava na ordem antiga às 16:59; corrigida às 17:03                                    | Conferia, venceu             |
| ADR 0057                                       | Falta citar `signalSubscriptions`                   | `grep -c`: 0                                                                           | Confere (pendente)           |
| Rascunho do corpo do PR                        | Em `/tmp`, "se ainda existir"                       | Existe, com os quatro `Closes`                                                         | Confere                      |
| Floci parado                                   | 32 containers                                       | A lista tem 32 linhas; `docker ps` mostra 2 no ar, sem nome de Floci                   | Confere                      |
| Árvore da friday                               | "Limpa"                                             | 1 arquivo alterado e 3 novos sem commit                                                | Não confere mais             |

Não conferi o PR #227, as issues, o Project e a esteira: ficam fora dos comandos permitidos no teste.

Teste a frio, parte 2 de 2 (próximos passos, lacunas e conclusão).

## (c) Próximos três passos

Descritos como eu faria só com a nota, às 16:59.

**1. Conferir o estado e se alguém ainda trabalha na worktree.** Dois agentes nos mesmos arquivos é o maior risco.

```bash
cd /home/mateus/work/Projects/estudos/playground
git -C .claude/worktrees/GH-179 status --short -uall
git -C .claude/worktrees/GH-179 log --oneline -5
git -C .claude/worktrees/GH-179 rev-list --count '@{u}..HEAD'
uptime; free -m; pgrep -af heavy-run
```

**2. Gerar os contratos de novo e conferir a diferença.** O do `run` foi editado à mão, e a tela depende dele. Depois, a frase no ADR 0057 (linha 56, "Inscrições") e o commit.

```bash
cd 
GRADLE_OPTS=-Dorg.gradle.daemon=false flock /tmp/claude-1000/process-platform-validation.lock ~/.claude/bin/heavy-run './gradlew --no-daemon :process:quarkusBuild :run:quarkusBuild :integration:quarkusBuild'
git diff -- apps/backend/process/openapi apps/backend/run/openapi apps/backend/integration/openapi
```

**3. Terminar a tela.** Leio o que já existe, relanço o agente (opus, `xhigh`) e confiro os tipos.

```bash
git diff -- apps/frontend
git ls-files -o --exclude-standard apps/frontend
GRADLE_OPTS=-Dorg.gradle.daemon=false flock /tmp/claude-1000/process-platform-validation.lock ~/.claude/bin/heavy-run 'pnpm exec tsc --noEmit -p apps/frontend/backoffice/tsconfig.json'
GRADLE_OPTS=-Dorg.gradle.daemon=false flock /tmp/claude-1000/process-platform-validation.lock ~/.claude/bin/heavy-run 'pnpm exec tsc --noEmit -p apps/frontend/backoffice-e2e/tsconfig.json'
```

**Eu conseguiria relançar a tela só com o que está escrito?** Sim, com ressalvas. Fontes do briefing:

- bloco da jarvis, item "SEM COMMIT": as três tarefas e a amostra;
- relatório de decisões, entrada das **16:29**, "Pendências que o retorno deixou": o porquê, as opções e o que fazer se o catálogo não trouxer tudo;
- relatório, entrada das **16:32**: a divisão entre os dois agentes;
- `contrato-escuta.md`: o campo, as regras e os exemplos;
- desenho da parte 1, seção 4.10: a tela da execução e o estado vazio;
- `retorno-180-181-painel.md`: a decisão que criou o mapa.

Faltava saber o que o agente já tinha terminado. Pelo código, quase tudo: o mapa `EVENT_CAPABILITY_BY_KIND` tinha sumido, os dois arquivos grandes estavam divididos (499 para 212 linhas e 399 para 202) e `signalSubscriptions` já estava no cliente, no falso, na tela e no e2e. O `retorno-179-painel-escuta.md`, gravado às 17:05 no scratchpad, confirma: as tarefas 1 a 3 "já estavam feitas", e os testes do Vitest ainda rodavam.

## (d) Lacunas

Nenhuma impede retomar.

1. **Atrasa.** O bloco manda refazer o briefing pela entrada das 16:32, que só resume. O conteúdo está na das 16:29, que ele não cita.
2. **Atrasa.** Não diz o que está pronto em cada tarefa da tela. "Pode não compilar" leva a refazer o que já estava feito.
3. **Atrasa.** Não achei o briefing original do agente (busquei `painel-escuta` em `plans/` e no scratchpad).
4. **Atrasa.** A auditoria de observabilidade depende do mapa da friday. O bloco não diz o que fazer se ele demorar nem se a jarvis pode escrevê-lo.
5. **Atrasa.** A rule e o programa da nota só existem na GH-179. Sessão aberta no checkout principal não carrega a rule, e só o bloco da friday diz onde está o programa.
6. **Atrasa.** "Menos os arquivos da friday" vem sem lista. Dá para tirar do `git diff` da GH-224: 37 no frontend, nenhum cruzando com os 56 pendentes.
7. **Atrasa.** Não diz quais testes de tela rodar antes do commit; só cita o `tsc`.
8. **Atrasa.** `/tmp` é `tmpfs` e some no reinício. Lá estão o corpo do PR, os logs que o relatório cita como fonte (`scratchpad/...`), a pasta da trava e, agora, o retorno das 17:05.
9. **Detalhe.** A nota não prevê a sessão antiga ainda viva. Eu teria relançado um agente sobre os mesmos arquivos.
10. **Detalhe.** Há dois comandos para gerar o contrato: `quarkusBuild` no bloco e `pnpm nx build run` no retorno da escuta. O bloco não explica a escolha.
11. **Detalhe.** Dá a contagem dos arquivos sem commit, mas a rule pede a lista.
12. **Detalhe.** O bloco se diz gravado às 16:58 e às 16:59.
13. **Detalhe.** Não cita o `.serena/project.yml` alterado no checkout principal.
14. **Detalhe.** Os caminhos são relativos e só valem a partir do checkout principal.

Às 17:06, a nota ainda era a das 16:58:25. Já tinham mudado o envio, a compilação da tela, a amostra e o retorno do agente. Pela rule, cada um desses marcos pede regravar o bloco.

Não alterei nada no repositório nem na nota. Criei três listas temporárias no scratchpad da jarvis e as mandei para a lixeira.

## (e) Conclusão

A nota basta sozinha para retomar: **sim, com ressalvas**. O estado gravado estava certo e os caminhos existem, mas o briefing da tela aponta para a entrada errada, o que o agente terminou só se descobre lendo o código e parte do material está em `/tmp`.
