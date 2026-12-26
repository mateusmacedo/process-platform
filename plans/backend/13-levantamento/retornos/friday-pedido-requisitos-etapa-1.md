# Pedido: fechar os requisitos das 17 fatias da primeira etapa (friday)

Você escreve a prova de cada requisito das minhas fatias, no formato que o programa `requisitos-fatia.py` lê. Não escreve código nem altera arquivo do repositório.

## Onde ler e onde escrever

- Leia o código e os documentos em `.` (a árvore final; não altere NADA nela, nem rode `git add`, `commit`, `checkout`, `reset` ou `stash`).
- Escreva só em `tmp/friday-13/pacote-165/requisitos/`: um arquivo por fatia (`requisitos-<fatia>.json`) e o `retorno.md`.
- O programa que lê os arquivos: `tmp/friday-13/roteiros/requisitos-fatia.py` (leia inteiro antes). Dois exemplos prontos: `.../GH-234/tmp/friday-13/pacote-231/requisitos-6-1.json` e `requisitos-19-2.json`.

## As fatias

| Lista (em `plans/backend/13-requisitos/`) | Issue | Desenho (em `plans/backend/13-partes/`) | Fatias                       |
| ----------------------------------------- | ----- | --------------------------------------- | ---------------------------- |
| `fluxos-de-sequencia.md`                  | 161   | `06-fluxos-de-sequencia.md`             | 6.8                          |
| `tarefas.md`                              | 163   | `08-tarefas.md`                         | 8.2, 8.5, 8.6, 8.7, 8.8      |
| `recursos-e-interacao-humana.md`          | 164   | `09-recursos-e-interacao-humana.md`     | 9.8, 9.4, 9.5                |
| `lacos-e-multi-instancia.md`              | 165   | `10-lacos-e-multi-instancia.md`         | 10.1, 10.2, 10.4, 10.5, 10.7 |
| `dados.md`                                | 169   | `14-dados.md`                           | 14.2, 14.3                   |
| `processo-raias-instancias.md`            | 170   | `15-processo-raias-instancias.md`       | F10                          |

Em cada desenho: a tabela "Escopo revisto em 25/12/2026" diz o que a fatia entrega (onde o desenho pede mais, vale a tabela); a seção "5. Fatias" traz os requisitos de cada fatia e a prova planejada.

## Como decidir cada requisito

Para cada requisito citado na fatia, leia a linha dele na lista (o que a especificação pede e o que faltava) e procure a prova no código. Três saídas:

1. **`proofs`** (atendido): existe teste que falharia se o comportamento sumisse. Escreva o caminho do arquivo entre crases e o nome exato do teste entre parênteses, como nos exemplos. Fontes, nesta ordem: os casos da suíte de conformidade (`packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/*Cases.java`, com o id do requisito em `new ConformanceCase("<id>", ...)`), os testes do serviço, os do painel e o e2e.
2. **`partial`** (também entra em `proofs`, com o que foi feito, como o programa exige): só uma parte existe. Diga o que falta, em uma frase.
3. **Fora**: o que o escopo revisto tirou, ou o que não mudou. Não entra no arquivo; entra no `retorno.md`, numa tabela por fatia com o motivo em uma frase.

Regras:

- Abra cada teste citado e confirme que ele prova aquele requisito, e não um parecido. Nome de teste sai do arquivo, copiado, e nunca da memória. Na dúvida entre atendido e parcial, é parcial.
- Não diga que um teste passou: diga só que ele existe e o que ele confere.
- Requisito que já está "atendido" na lista só entra se a fatia trouxe prova melhor.
- Requisito citado em duas fatias entra só na que o fecha.
- Já se sabe: 04:04-182 é provado pelos testes da tarefa avulsa no worker (`AdHocTasks`) e pelo e2e; 01:01-420 NÃO é atendido (a repetição não tem id próprio); 09:09-095, 09:09-098 e 07:07-111 têm prova em `NodeTypesTest` (`activityBlocksKeepTheActivityTheConnectionAndTheInput` e `theMessageTasksReferTheMessageAndTheReceivedDataMayStayOut`).
- Os retornos em `plans/backend/13-levantamento/retornos/friday-*.md` trazem tabelas de requisito e prova de várias fatias; use como pista e confira no código.
- Texto em português, com acentos, sem travessão, frase curta. Sem caminho absoluto da máquina.

## Conferência antes de entregar

Escreva um script seu (na mesma pasta `requisitos/`) que confira, para cada JSON: o JSON é válido; cada id existe na lista; cada arquivo citado existe na GH-165; cada nome de teste citado aparece no arquivo citado. Rode, corrija até zerar e diga o resultado no retorno. O programa `requisitos-fatia.py` altera a lista: NÃO o rode na GH-165. Para ensaiar, copie a pasta `plans/backend/13-requisitos` para `requisitos/ensaio/plans/backend/13-requisitos` e rode com `requisitos/ensaio` como worktree.

## Limites

- Nada pesado: nenhum Gradle, `nx`, `tsc`, Vitest, build ou e2e. Não use o Serena. Não abra outro agente.
- Espere tarefas dentro do seu turno, por comando com tempo limite; encerre o turno só com o retorno final gravado.
- Escreva os JSON fatia por fatia, à medida que fecha cada uma, para eu poder acompanhar.

## Retorno (`retorno.md`)

Por fatia: quantos atendidos, parciais e fora; a tabela dos parciais (o que falta) e dos que ficaram fora (o motivo); qualquer requisito que o escopo revisto promete e que NÃO tem prova no código, no topo, com destaque; as decisões que você tomou, cada uma com as opções, a escolhida e o porquê. Na mensagem final, só um resumo de até 25 linhas.
