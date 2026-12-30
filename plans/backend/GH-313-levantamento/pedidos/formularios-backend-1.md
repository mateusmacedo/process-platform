# Pedido ao backend: a opção que a expressão cita precisa existir (pacote 3, passo 3.1)

Leia `formularios-regras.md`, `regras-comuns.md` e as seções 1, 2 (3.1), 6 e 7 do desenho.

## Fazer

1. **Primeiro** a assinatura combinada, compilando sozinha, para o qa escrever contra ela: `Checked.comparisons`, `Comparison` e `Operator`, e os construtores e dublês que a mudança atinge no código principal.
2. No `process-cel`, extrair as comparações na mesma caminhada da árvore de `DataReferences`, sem segunda leitura do texto: `==` e `!=` com a constante de qualquer lado, `in` com lista constante, `startsWith`, `endsWith`, `contains`, `matches` e o uso dentro de `all`, `exists`, `filter` e `map` sobre um grupo.
3. No `process`, conferir na validação e na publicação: se o caminho é campo de escolha, do topo ou de subcampo, cada literal de `==`, `!=` e `in` é uma opção, com comparação exata; nas quatro de texto, ao menos uma opção satisfaz. `matches` usa a mesma semântica do motor, e nunca a regex do Java sem limite.
4. **Onde vale**, um por um, no seu retorno com arquivo e linha: condição de ramo, valor inicial, entradas e saídas de subprocesso, entradas de atividade, correlação e assinatura, candidatos, textos com interpolação, tempo de borda, repetição, script e regra de exibição. O caminho que não passar pelo ponto comum ganha a chamada dele.
5. Processo já publicado continua valendo: nada muda na leitura nem no `run`.
6. Observabilidade: a publicação recusada diz o código do problema e a contagem, em linha e medida, sem o texto da expressão nem o valor da opção. Confira antes se já existe algo assim e reuse.

Seus arquivos: `packages/process-cel/src/main`, `packages/process-graph/src/main`, `apps/backend/process/core/src/main` e `apps/backend/process/src/main`. Retorno: `../retornos/formularios-backend-1.md`.
