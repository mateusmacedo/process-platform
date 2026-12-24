# Pedido ao agente `scout-155`

Aberto em 2026-12-24T15:38 (UTC). Descrição: Achados do Escoteiro GH-155.

Projeto process-platform. Você implementa a issue #155, "Achados do Escoteiro da entrega 13: arranjo, normalização de texto e documentação" (Refactor). Trabalhe SÓ na worktree (branch refactor/GH-155-scout-findings-of-delivery-13).

Regras que valem para você (definições do mantenedor):

- Nada deduzido, suposto ou pressuposto: leia o código e as instruções antes de escrever; o que não der para conferir, diga no retorno.
- Siga à risca o AGENTS.md da raiz, apps/frontend/AGENTS.md, apps/frontend/backoffice/AGENTS.md, as rules de .agents/rules (typescript, file-organization, file-size-limits, testing-conventions) e a rule nextjs-16 do painel. Código e nomes em inglês; texto de tela, comentários, descrições de teste e documentação em PT-BR com acentuação correta; nenhuma menção a IA, assistente ou ferramenta de geração.
- Comentário só do porquê, acima da declaração (WHY: ou NOTE:), nunca dentro do corpo. TypeScript do projeto: duas ou mais entradas viram um objeto de parâmetros com tipo nomeado e campos readonly; export nomeado; sem any.
- Não faça commit, push nem PR; não crie issue; não mexa em arquivo fora da sua lista; não abra subagentes.
- Não rode nx, tsc, build, suíte inteira nem e2e. Pode rodar um arquivo de teste por vez pelo Vitest, com `~/.claude/bin/heavy-run 'pnpm nx test backoffice -- <caminho do spec>'` ou do jeito que o projeto roda um spec só (confira no project.json e no AGENTS.md), sempre um de cada vez.
- Nunca apague arquivo com rm: use trash. Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

Três achados, todos conferidos no código da main:

1. Arranjo automático: `apps/frontend/backoffice/src/app/(painel)/processos/model/auto-layout.ts` calcula as colunas com `BLOCK_SIZE.width` (180 px, de `./geometry`), mas com o símbolo da notação alguns blocos passam disso (Tarefa automatizada 214 px, Enviar mensagem 194 px, Subprocesso 194 px), e o vão entre colunas cai de 48 para 14 px. Faça o arranjo usar a largura medida de cada bloco quando ela existir (o React Flow guarda a medida do nó; confira como o editor chama o arranjo e que dado do nó está disponível, sem importar o React Flow dentro de `processos/model`), mantendo `BLOCK_SIZE.width` como padrão para o bloco ainda sem medida. A coluna usa a largura do bloco mais largo dela. Rascunhos e arranjos de blocos de 180 px não mudam de posição. Teste no spec do arranjo: bloco mais largo que o padrão não reduz o vão; blocos sem medida ficam como hoje.
2. Normalização de texto repetida em três lugares: `processos/model/text-match.ts` (`normalizedText`), `quadro/model/search.ts` (`normalizeText`) e `processos/model/draft-legacy.ts` (`normalized`). `quadro` e `processos` não se importam (AGENTS.md do painel): promova a função para `src/shared` (o lugar e o nome do arquivo seguem a skill skill-react-component-structure e os vizinhos de `src/shared`; leia antes), com o teste junto, e faça os três usarem a mesma. Confira antes que as três fazem exatamente o mesmo; se alguma diferir (por exemplo, trim ou caixa), registre a diferença e preserve o comportamento de cada chamador. Atualize todos os imports (busque todos os usos) e mande para a lixeira o arquivo que ficar órfão, com o spec dele.
3. Documentação: no `apps/frontend/backoffice/README.md`, linha 23, o link `[Processos](#processos)` aponta para uma seção que não existe: confira os títulos do README e corrija o link para a seção certa (ou tire o link, se não houver seção de processos). No `docs/adr/0016-react-flow-no-editor-de-processos.md`, linha 13, a frase diz que a validação do processo fica em `processos/model`; hoje a validação do grafo é do serviço `process` (ADR 0039, e a seção "API do painel" do AGENTS.md do painel): corrija só essa frase, dizendo o que fica em `processos/model` (confira no código o que há lá: regras de conexão, histórico, ramos, duplicação) e que a validação é do serviço.

Arquivos que você pode alterar: os citados acima, os specs deles, o arquivo novo em `src/shared` com o spec, e os arquivos que importam as funções de normalização (só a linha do import e o nome da função). Nada além disso.
Antes de terminar rode: `pnpm exec biome check` nos arquivos alterados (com `--write` para formatar), `node tools/ai/check-legacy-name.mjs` e os specs afetados, um de cada vez.

Retorno: grave o relatório completo em scratchpad/retorno-155.md (cada decisão com as opções, a escolhida, o porquê e a fonte; o que não foi testado; os arquivos alterados; a saída resumida de cada spec rodado) e devolva um resumo de até 30 linhas com o caminho do relatório e a lista de arquivos.
