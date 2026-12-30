# Pedido ao qa: testes do grupo com todos os tipos (passo C3 do pacote 3), #352

Valem as `regras-comuns.md`, com a worktree `GH-352`. Leia o `../retornos/formularios-grupo-1.md` (assinaturas, casos a provar e testes que esperam o comportamento antigo), o `desenho-pacote-3.md` (3.2 e 3.3) e as entradas 38, 95 e 96 do `GH-313-relatorio-de-decisoes.md`.

## Arquivos exclusivos

`src/test` e `src/testFixtures` de `packages/{process-cel,process-graph,process-document,task-persistence,run-persistence}`, `apps/backend/{process,task,run}/**`, e os exemplos de `packages/contracts/examples`. Nada de código de produção, Go, infraestrutura ou painel.

## O que entregar

1. Os testes que esperavam o comportamento antigo passam a dizer o novo, cada um com o motivo no retorno. O exemplo inválido do contrato que virou válido é trocado por um que continua inválido, e ganha um válido.
2. Cada caso da lista "Casos a provar" do retorno, no núcleo quando a regra mora nele, e pela API quando a prova é do contrato ou do status.
3. A ida e volta na persistência do `task` e do `run`: subcampo com tipo de item, arquivo e conferência, e célula com arquivo.
4. Compatibilidade: definição, versão, tarefa e execução gravadas antes, lidas do formato antigo escrito no teste, e a repetição de um histórico antigo do Temporal, no molde do teste de replay que já existe.
5. O log e as mensagens de erro sem valor de campo, com um marcador no dado.
6. O maior formulário válido: 50 linhas, no limite dos 100 KiB, até a gravação.

Divergência entre o código e o desenho não se resolve no teste: descreva no retorno, com arquivo e linha.

Java não se roda: escreva, diga que não rodou, e liste por teste a sabotagem de uma linha que o derruba.

Retorno: `../retornos/formularios-grupo-qa.md`.
