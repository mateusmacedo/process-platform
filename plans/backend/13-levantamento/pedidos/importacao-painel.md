# Pedido ao agente `importacao-painel`

Descrição: a tela de importação de contrato, o contrato na aba de interfaces, a reimportação e o bloco guiado pela operação, com o e2e (fatias I6, I7 e a parte de e2e da I14 da issue #186).

Escrito em: 26/12/2026 06:13. Revisto em 26/12/2026 09:20: abre com o painel dos inícios já na base e com os leitores ainda em andamento, porque a seção 6.1 do desenho fixa a rota inteira.

## O que mudou desde a primeira versão deste pedido (vale sobre o resto)

- **A base já tem** o painel dos inícios, o núcleo da importação, objeto e lista na operação (I10), o conector SOAP (I11) e a operação na chamada (I3). Leia também `plans/backend/13-levantamento/retornos/retorno-importacao-objeto-e-lista.md` e `retorno-importacao-conector-soap.md`.
- **A fatia I10c é sua**: o bloco guiado pela operação aceita objeto e lista na entrada (`properties/activity-inputs-editor.tsx`), com uma expressão por campo do topo, e oferece os campos de dentro da resposta aos blocos seguintes, no formato que o catálogo de dados do painel já usa para dado estruturado. A lista simples da resposta serve de fonte do "para cada".
- **Códigos de validação**: `binding-structure-not-carried` e `operation-structure-required` não existem mais. Entram `binding-structure-misplaced` e, nos dois transportes, `binding-field-without-place`. A lista que vale é a do código (`ServiceContractRules.java`, `ServiceBindingRules.java` e `OperationContractRules.java`, em `apps/backend/process/core`).
- **O catálogo de atividades** tem agora quatro entradas (`packages/contracts/activities`): `http.operation.v1` e `soap.call.v1` vêm com `contract: "operation"`. O contrato e o leitor do painel leem esse membro, e o falso do e2e já serve as entradas direto dessa pasta. A atividade guiada só aparece com uma operação escolhida.
- **A rota de importação ainda não está na sua base.** O agente `importacao-leitores` a escreve na worktree dele, em `.claude/worktrees/agent-a23fd74ae3046c69f/` (só leitura para você): o núcleo da proposta está em `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/` (`ContractProposal`, `ContractIndex`, `ContractOperation`, `ContractNotice`), e a rota entra em `apps/backend/process/openapi/openapi.yaml`. Siga a seção 6.1 do desenho e confira com o que estiver escrito lá antes de cada item que usa a rota e de novo no fim; onde divergirem, vale o código dele. Não copie arquivos dele para a sua worktree: a junção é de quem orquestra. O e2e da importação só passa depois dela; escreva-o assim mesmo e diga isso no retorno.
- **WSDL e Swagger 2** dependem de uma escolha do mantenedor sobre biblioteca. A tela não os oferece no passo 1, e o arquivo desses formatos mostra a recusa que a rota devolve, com texto que diz o que aceitamos hoje. Nada na tela pode supor que eles existam, nem dificultar que entrem depois.
- **Ordem de entrega**: 1, 4 (com a I10c), 5, 2, 3 e 6. O que não usa a rota vem primeiro.
- **Testes vizinhos**: antes do retorno final, rode também os arquivos de teste antigos que importam os módulos que você alterou, um por vez. No painel dos inícios, cinco testes antigos quebraram e só apareceram na junção.
- **Teste e tipo**: confira à mão os tipos contra os contratos de `src/shared/api`; o `tsc` roda na junção.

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
