# Pedido ao agente `importacao-painel`

Descrição: a tela de importação de contrato, o contrato na aba de interfaces, a reimportação e o bloco guiado pela operação, com o e2e (fatias I6, I7 e a parte de e2e da I14 da issue #186).

Escrito em: 26/12/2026 06:13. Abre depois que os leitores e a rota (`importacao-leitores`) e o painel dos inícios (`inicios-painel`) estiverem com commit.

Projeto process-platform. Você trabalha SÓ na worktree isolada em que abriu. Sua camada é o PAINEL: `apps/frontend/backoffice` e `apps/frontend/backoffice-e2e`. A API, o BFF, a execução e os conectores são de outros agentes e já estão prontos.

## De onde você parte

Leia INTEIROS, antes de escrever:

- o desenho, `plans/backend/13-partes/01b-importacao-de-contratos.md`: as seções 2, 3.3, 4.3, 5.4 a 5.6, 6 e 7, as fatias I6, I7 e I14 da seção 8.2 e, na seção 10, as decisões DC-02, DC-10, DC-12, DC-13 e DC-14. Vale sempre a opção escolhida nele;
- `plans/backend/13-levantamento/retornos/retorno-importacao-nucleo.md` (o JSON do documento e os códigos de validação) e `retorno-importacao-leitores.md` (a rota, a proposta e os códigos de erro). Onde eles e o desenho divergirem, vale o código;
- `apps/frontend/AGENTS.md`, `apps/frontend/backoffice/AGENTS.md`, `apps/frontend/backoffice-e2e/AGENTS.md`, a rule `nextjs-16` e as skills `skill-react-best-practices` e `skill-react-component-structure`;
- as rules `login-required`, `frontend-delivery` e `observability-delivery` da raiz.

## Entregue, nesta ordem (grave o retorno a cada item)

1. **O rascunho não perde o vínculo**: abrir e salvar um processo com contrato importado mantém `implementationRef`, `endPoints` e `serviceContracts`. É o primeiro teste, antes de qualquer tela.
2. **O diálogo de importação**, com os três passos, todos os estados da tabela 6.3 e o exemplo de JSON.
3. **O contrato na aba**: o cartão, a conexão que se troca ali e atualiza os blocos que ainda usavam a antiga, "Atualizar com novo arquivo" e "Remover".
4. **O bloco guiado pela operação** e os campos da resposta oferecidos aos blocos seguintes.
5. **A leitura**: a versão publicada e a execução mostram a linha do transporte.
6. **E2E**: importar, escolher operações, montar o bloco, publicar e reimportar com um campo novo, com a API simulada no navegador e conferida contra o OpenAPI do serviço.

Todo código de erro da rota e da validação tem texto em português que diz o que aconteceu e o que fazer. Nenhum componente do CoreUI PRO.

Acessibilidade: o diálogo se usa só com o teclado, o foco volta para o botão que o abriu, e o que muda sozinho é anunciado.

## Regras

Valem as regras do pedido `plans/backend/13-levantamento/pedidos/importacao-nucleo.md`, seção "Regras", com estas diferenças:

- Arquivos que você pode alterar: `apps/frontend/backoffice/`, `apps/frontend/backoffice-e2e/` e o seu retorno. Precisou de mudança na API, pare no ponto e descreva no retorno.
- Um arquivo do Vitest por vez você pode rodar, sempre assim: `~/.claude/bin/heavy-run 'cd apps/frontend/backoffice && pnpm exec vitest run <arquivo> --maxWorkers=2'`. Não rode a suíte, o e2e, o build, o `tsc` nem o nx.
- TypeScript estrito, sem `any`. Textos da tela em português, com acentuação correta. O Biome formata: aspas simples, 2 espaços, 80 colunas.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-importacao-painel.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, no formato que o pedido do núcleo pede: o que mudou em relação ao desenho, cada decisão com as opções, cada estado da tela com o teste, os textos de erro, o roteiro da conferência pela tela, o texto para o guia de uso, o que não foi testado e a lista de arquivos por projeto. A mensagem final tem no máximo 40 linhas, com o caminho do retorno.
