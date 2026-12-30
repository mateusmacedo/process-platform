# Retorno do arquiteto: #278

## Arquivos

- `../levantamento-editor.md` (passo 3.1, com a lista fechada de operações).
- `../desenho-descrever-processo.md` (desenho, decisões E1 a E13, casos e passos).

Nenhum código alterado; nada rodado (só leitura).

## Achados que mudam o trabalho

1. Falta operação para o ramo padrão: sem ela, o exemplo de referência não vira decisão automática (`setDefaultBranch`, E2).
2. O corpo do pedido não tem o documento em edição; o recurso passa `null` (`SuggestionsResource.java:124`), embora o núcleo aceite (E7).
3. A Convergência (entrada 73) ainda não está em `StepBlocks.java:13-15`.
4. O editor descarta propriedade desconhecida na leitura, sem contar (`draft-fields.ts:48`).
5. Não há contador de edição local; o armazenamento guarda o id da revisão, e o pedido pede o número.
6. "Novo processo" nasce com o desenho de exemplo (E9).

7. O Início não aceita campos: o formulário do exemplo vai numa tarefa "Informar pedido".

## Passos por papel

Onda 0: backend (assinaturas e OpenAPI), depois frontend-modelo (tipos). Onda 1: qa-núcleo e BFF, qa-painel. Onda 2: backend, frontend-modelo. Onda 3: BFF, frontend-tela, devops. Onda 4: e2e e documentação (quem orquestra ou arquiteto, dono do ADR 0065). No máximo três ao mesmo tempo.

## Questões que ficaram (nenhuma trava; segui a recomendada)

1. Pergunta agrupada para Início, Fim e Convergência sem trecho (E6). Alternativa: só um rótulo "estrutural".
2. Responsável pendente grava `candidates: []` (ninguém), e a validação acusa o erro (E13). Alternativa: não aplicar o bloco.
3. Cada rodada de respostas é um pedido novo e pago (E5).
4. Posição final na chegada: ramos ficam empilhados numa coluna (E14). Alternativa: segurar o bloco até a ligação chegar.
5. `editing` não vira campo; o painel deduz da última parte (E15).
6. A opção aparece com `processes:create`, como diz a issue; salvar o desenho deve pedir também `processes:update` (não conferido na rota do `process`).
7. Aplicar com erro de validação de desenho incompleto é permitido (E10).

## Não conferido

- ADR 0058 não foi relido (usei o que o plano da parte 3 diz do item 13).
- `serializeDocument` manter `candidates: []` (a leitura mantém; vira teste).
- Se o `process` preserva propriedade desconhecida ao gravar.
- Se 60 partes e o limite de contexto bastam com o `document`.
- `useSuggestion` não foi lido por inteiro: conferir se aceita `document` e várias rodadas.

## Observação

As `regras-comuns.md` citam a worktree `GH-322` e a GH-313; vale o pedido (worktree `GH-276`).
