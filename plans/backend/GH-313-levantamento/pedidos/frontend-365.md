# Pedido ao frontend: espaço de trabalho ativo (#365), primeira rodada

Objetivo: o painel troca de espaço pelo menu do usuário, leva o espaço no endereço, zera as telas na troca e mostra o nome no rodapé. O que depende do serviço de acesso fica para a segunda rodada.

## Onde trabalhar

- Pasta: `/home/mateus/work/Projects/estudos/playground/.claude/worktrees/GH-365`, branch `feat/GH-365-active-workspace`, com as dependências instaladas. Todo comando do Bash começa com `cd` absoluto para ela. Não edite nenhuma outra pasta, com uma exceção: o arquivo de retorno.
- As regras de `regras-comuns.md`, nesta mesma pasta de pedidos, valem todas, trocando a pasta de trabalho pela de cima.
- Escrita: `apps/frontend/backoffice/src/**`, menos os testes (`*.spec.*`), que são do qa. Se um teste que já existe quebrar por uma mudança pedida, não o edite: liste no retorno o arquivo, a asserção e o motivo.

## Ler antes

1. A issue: `gh issue view 365 -R mateusmacedo/process-platform`.
2. O desenho: `../desenho-espaco-ativo.md`, inteiro. Ele foi feito só por leitura e não passou por outra conferência: confira cada trecho no código antes de usar e aponte o que estiver errado.
3. As respostas às dúvidas da seção 6 do desenho, na entrada 18 de `../../GH-313-relatorio-de-decisoes.md`: o parâmetro é `espaco`; os últimos usados ficam na conta, até 5; a rota nova leva chave de idempotência; o backend vem depois do pacote do acesso.
4. `apps/frontend/backoffice/AGENTS.md` e a rule `nextjs-16`. Componente do CoreUI: conferir a API nos tipos instalados.

## Fazer nesta rodada

1. **Resolução do espaço** (D1 e D2 do desenho): função pura em `core/session/active-workspace.ts`, na ordem endereço, aba (`sessionStorage`), conta e primeiro da lista. A parte da conta entra como argumento opcional, vazio por enquanto. O endereço com um espaço que a pessoa não alcança leva à recusa, sem o nome e com a opção de escolher outro. Aba com espaço perdido abre o próximo, com aviso.
2. **Endereço**: um módulo único monta os endereços do painel com o espaço, e todos os montadores da seção 2.4 passam por ele, inclusive o menu lateral. Confira se há outros além dos listados.
3. **Troca** (D3 e D4): zera o conteúdo num ponto só, vai para a raiz da seção com o espaço novo e pergunta antes quando há alteração não salva.
4. **Menu, busca e rodapé** (D6): item no menu do usuário que abre o diálogo com busca e lista, uso completo pelo teclado, foco devolvido ao fechar, dois temas; nome no rodapé; o seletor sai do cabeçalho. Na lista, o espaço ativo aparece marcado. Com um espaço só, o menu mostra o nome sem oferecer a troca.
5. **Tempo real** (2.3): um aviso em trânsito do espaço anterior não chega à tela nova. Confira o caminho e corrija se for preciso.

## Fora desta rodada

A rota e o campo do serviço de acesso (`shared/api/access-api.ts`), o campo novo da sessão, o relato da recusa em `client-events.ts`, o e2e e os documentos. Deixe pronto o ponto de encaixe e descreva-o no retorno.

## Conferência

Biome nos arquivos alterados (`./node_modules/.bin/biome check <arquivos>`) e, pelo `~/.claude/bin/heavy-run`, um arquivo do Vitest por vez, dos que cobrem o que mudou. O `tsc` e a suíte são de quem orquestra. Não suba o painel.

## Retorno

`/home/mateus/work/Projects/estudos/playground/.claude/worktrees/GH-322/plans/backend/GH-313-levantamento/retornos/frontend-365-1.md`, com o que `regras-comuns.md` pede e, para o qa, a lista de comportamentos a testar, com o arquivo e o nome acessível de cada controle.
