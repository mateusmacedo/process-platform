# Construção do pacote 1: regras comuns

Pacote 1: #323 (edição simultânea), #324 (registro de mudanças) e #327 (escritas simultâneas), na branch `fix/GH-323-concurrent-edits`. O cadastro do agente (#286) vem depois, por cima.

Trabalhe só na worktree `.claude/worktrees/GH-323` (a partir da raiz do repositório). Leia antes: a issue (`gh issue view <n> -R mateusmacedo/process-platform`), o `AGENTS.md` do escopo, as rules de `apps/backend/.agents/rules/` ou de `apps/frontend`, e o contrato em `plans/backend/GH-285-levantamento/pedidos/contrato-revisao.md`.

## Restrições, com o motivo

- **Só os arquivos da sua lista.** Outros dois agentes editam a mesma worktree agora. Precisou de arquivo de fora: pare nesse ponto, escreva no retorno o que falta e siga com o resto.
- **Sem Gradle, `nx`, `pnpm install`, build, Docker, Floci nem `git` que grave** (commit, stash, checkout, reset). A máquina roda uma validação pesada por vez, e quem orquestra a faz. **Não compile nem rode Java por outro caminho** (`javac`, JUnit direto): o resultado não vale, e em 30/12/2026 isso escondeu um teste que falhava.
- Pode rodar, pelo `~/.claude/bin/heavy-run`: um arquivo do Vitest por vez, e o `go test` de um serviço. Biome e os `node tools/ai/*` rodam direto. Se `node_modules` ainda não existe na worktree, a instalação está na fila: escreva o código e rode depois; se não chegar até o fim, diga no retorno o que não rodou.
- Ao esbarrar numa restrição, pare e diga o que precisa. Chegar ao mesmo resultado por outro caminho é descumprir a regra.
- Sem subagentes. Sem mudar nada no GitHub.
- Teste existente só muda quando o comportamento mudou por este contrato; diga qual e por quê.

## Ordem

1. Escreva primeiro os **testes que reproduzem o defeito pela borda que já existe hoje** (HTTP, persistência ou caso de uso), que compilem contra o código atual. Antes de tocar em produção, grave-os com `git diff -- <arquivos de teste>` (e `git diff --no-index /dev/null <arquivo>` para arquivo novo) em `tmp/repro/<serviço>.patch`. Quem orquestra roda esse patch sobre a `main` para provar que falham.
2. Depois a correção, os testes de cada camada, a observabilidade (log, medida ou trace da recusa, com teste, no padrão do vizinho), o contrato, o README do serviço e o ADR indicado.
3. O que não se reproduz fica escrito no retorno, com a prova.

## Código

Java no formato do Spotless (`tools/java/eclipse-formatter.xml`, 80 colunas), nomes reveladores, comentário só acima da declaração e só com o porquê (`WHY:`, `NOTE:`). Reuse o que o serviço já tem. Nomes e mensagens de commit em inglês; texto de tela e documentação em português com acento.

## Retorno

Grave em `plans/backend/GH-285-levantamento/retornos/<nome>.md`, em português: arquivos alterados por projeto; o que cada critério de aceite ganhou, com o teste que o prova; decisões, cada uma com opções, escolhida, porquê e fonte; o que não foi rodado; o que ficou de fora. Na resposta final, só um resumo de até 40 linhas com o caminho do arquivo. Espere tudo dentro do seu turno e só encerre com o retorno gravado.
