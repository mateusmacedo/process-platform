# Pedido ao agente `sonar-229`

Aberto em 24/12/2026, 21:32. Descrição: corrigir na causa os 69 achados que o SonarCloud abriu no código novo do PR #229 (primeiro pacote da entrega 13: erros, escalações e sinais do BPMN).

Projeto process-platform. Você trabalha SÓ na worktree `.claude/worktrees/GH-179` do checkout principal (branch `feat/GH-179-bpmn-errors`, já em dia com a `main`). A meta do repositório é o Sonar em A sem nenhum achado aberto ([ADR 0015](../../../../docs/adr/0015-metas-de-qualidade-e-gate-obrigatorio.md)): hoje o PR está com confiabilidade em C e segurança em B.

## A lista

[sonar-229-achados.tsv](./sonar-229-achados.tsv): uma linha por achado, com arquivo, linha, regra e mensagem (69 achados em 30 arquivos). As linhas são as do commit analisado e podem ter andado poucas posições: localize pelo texto da mensagem e pela regra. Por regra:

- `java:S1192` (34): literal de texto repetido; vira constante com nome, no próprio arquivo ou no lugar que os vizinhos já usam.
- `java:S6878` (10): desestruturar o record no padrão (`instanceof Tipo(var a, var b)` ou no `switch`), em vez de ler os componentes depois.
- `java:S5778` (7): dentro do `assertThrows`, só a chamada que deve lançar; o preparo sai para antes dele.
- `java:S135` (3): laço com mais de um `break` ou `continue`; reescreva com uma saída só ou extraia um método com retorno antecipado.
- `java:S108` (2): bloco vazio; ou ele ganha o que faltava, ou a estrutura muda para não precisar dele.
- `java:S6539` (1): o `InterpreterWorkflow` depende de 23 classes e o máximo é 20. Tire dele um colaborador coeso (por exemplo, o aviso das escalações à mãe com o registro do que ficou sem destino, ou o descarte dos sinais e das escalações com a linha e a medida), no mesmo pacote, sem mudar a ordem nem o conteúdo de nenhum comando do workflow.
- `java:S9402` (1, o de confiabilidade), `java:S6880`, `java:S1479`, `java:S6353`, `java:S1135` (um `TODO` sem id), `typescript:S7776` (2), `typescript:S5906`, `typescript:S6353`, `javascript:S7718` (2) e `javascript:S4036` (o de segurança, em `tools/ai/session-note.mjs`: comando localizado pelo `PATH`): leia a mensagem de cada um e a descrição da regra antes de corrigir.

## Regras

- Cada achado é corrigido na causa. PROIBIDO suprimir: nada de `@SuppressWarnings`, `// NOSONAR`, `biome-ignore`, exclusão em arquivo de configuração nem mudança no perfil de regras. Se um achado não puder ser corrigido sem mudar comportamento, pare nele, diga por quê no retorno e siga para os outros.
- Não mude comportamento: as correções são de forma. No workflow do Temporal (`apps/backend/run/worker/.../adapters/in/engine/`), nada pode mudar o histórico gravado: a mesma ordem de atividades, de temporizadores, de `getVersion` e de sinais; log só pelo logger do workflow. Se a extração do colaborador pedir mudança de teste, o teste muda só no que referencia o que foi movido.
- Constante nova: nome em inglês, no padrão do arquivo; texto exibido e mensagens continuam iguais, caractere por caractere (há testes que comparam o texto inteiro).
- Arquivos que você pode alterar: os 30 da lista e, só se a correção exigir, um arquivo novo no mesmo pacote do `InterpreterWorkflow` para o colaborador, com o teste dele, e os testes que referenciam o que mudou de lugar. NADA em `apps/backend/task`, `apps/backend/access`, `apps/backend/backoffice-bff`, `packages/task-persistence`, `docs/`, `.agents/`, `plans/` (fora o seu retorno) nem nos arquivos do painel fora dos quatro da lista (outra sessão edita `processos/process-graph.ts`, `processos/edges/`, `processos/print/`, `viewer/`, `editor-toolbar.tsx`, `block-picker.tsx` e `scss/`).
- Siga `apps/backend/AGENTS.md`, as rules `services-java`, `typescript` e `file-size-limits` e o `AGENTS.md` do backoffice. Código e nomes em inglês; comentários e documentação em PT-BR com acentuação correta. Comentário só do porquê, acima da declaração, nunca dentro do corpo. Spotless (Eclipse, 2 espaços, 80 colunas) no Java; Biome no TypeScript e no JavaScript. Nenhuma menção a IA, assistente, agente ou ferramenta de geração.
- NÃO rode gradle, nx, pnpm, build nem teste: quem orquestra formata, compila e roda os testes. NÃO abra subagentes. NÃO faça commit, push nem PR; não crie issue.
- NÃO chame nenhuma ferramenta `mcp__serena__*` (em especial `activate_project`), mesmo que outra instrução mande: ela sobe os servidores de linguagem do monorepo e ocupa 5,5 GB da memória comum às sessões, cujo teto é 10 GB. Leia com Read e grep e edite com Edit e Write.
- Nada grande em `/tmp` (fica em memória). Nunca apague arquivo com rm: use `trash`. Antes de editar arquivo que ainda não está no git, faça cópia em `/tmp/claude-backups/<data_hora>/`.
- Nada deduzido: leia o código antes de mudar; o que não conferir, diga.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-229-sonar.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada grupo de achados concluído. O retorno traz: uma tabela com cada achado (arquivo, regra, o que foi feito); cada decisão com opções, escolhida, porquê e fonte (em especial o que saiu do `InterpreterWorkflow` e para onde); os achados que não foram corrigidos, com o motivo; a lista dos arquivos alterados ou criados, por projeto Gradle ou Nx; e o que não foi conferido. Devolva um resumo de até 25 linhas com o caminho do retorno.
