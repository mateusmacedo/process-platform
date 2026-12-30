# Pedido ao backend: grupo com todos os tipos (passo C1 do pacote 3), #352

Valem as `regras-comuns.md`, com a worktree `GH-352`. Leia o `desenho-pacote-3.md` (3.2, dado, segurança, observabilidade, desempenho e o passo C1), a entrada 38 do `GH-313-relatorio-de-decisoes.md` (raiz `linha.<campo>`, grupo até 100 KiB, lote com 50 valores distintos), a entrada 95 e o contrato do lote em `../retornos/formularios-lote-1.md`.

## Arquivos exclusivos

`packages/process-graph/src/main`, `packages/process-document/src/main`, `packages/process-cel/src/main`, `packages/{task,run}-persistence/src/main`, `apps/backend/process/**/src/main`, `apps/backend/{task,run}/**/src/main`, os `openapi.yaml` de `process`, `task` e `run` e `packages/contracts`. Nada de testes nem dublês: um qa os escreve depois. O serviço Go e a infraestrutura não são seus.

## O que entregar

1. O subcampo aceita texto longo, lista e arquivo, com as mesmas validações do campo de topo; grupo dentro de grupo continua recusado.
2. Condição do subcampo com `formulario.<campo>` (anterior no topo) e `linha.<campo>` (anterior na mesma linha), na validação, na publicação e no preenchimento. O oculto não é exigido, conferido nem gravado. A regra é uma só: não a escreva duas vezes para `task`, `run` e simulação.
3. O endereço de célula `<campoDoGrupo>/<linha>/<subcampo>`, com a linha a partir de 1, nos erros, no veredito e no "não conferido".
4. No `task`, a conferência na decisão pelo lote do worker: valores distintos, o teto de 50 com recusa clara, `429` do lote, e o indisponível seguindo a regra de cada campo (bloqueia ou deixa passar com registro). O arquivo dentro de grupo usa o mesmo caminho seguro do arquivo de topo.
5. O teto de 100 KiB por grupo serializado, na decisão, na resolução do incidente e na simulação.
6. A opção citada (`choice-option`) também em `linha.<campo>`, que ficou de fora do passo anterior.
7. Compatível com o que já está gravado: definição, versão, tarefa e execução antigas continuam lendo igual, e o histórico do Temporal repete sem mudança.
8. Observabilidade no padrão do vizinho, sem valor de campo em log, medida ou trace.

A resolução do incidente com conferência e a exceção (3.3) são do passo D: deixe só o ponto de encaixe que ele precisa.

Java não se roda: escreva, diga que não rodou e liste o que rodar. Se perceber que o passo não cabe inteiro, termine e deixe compilável a parte de `process-graph`, `process-document` e `process`, e diga exatamente o que falta.

Retorno: `../retornos/formularios-grupo-1.md`, com as decisões, com opções, as assinaturas novas para o qa, os casos que ele precisa provar e o que não foi conferido.
