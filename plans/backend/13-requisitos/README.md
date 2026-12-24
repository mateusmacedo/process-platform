# Requisitos da entrega 13, por parte

Listas fechadas do que a especificação BPMN 2.0 exige e do que a plataforma tem, levantadas em 24/12/2026 para a [entrega 13](../13-catalogo-de-nos-bpmn.md). Cada requisito aparece em exatamente uma lista.

## Como ler uma linha

`- **07:07-012** (semântica) elemento: o que a especificação diz. Seção e linha. Falta: o que falta. Camadas: onde mexer.`

- **Identificador**: a faixa do texto da especificação (01 a 12) e o número do requisito nela.
- **Tipo**: `elemento` (o elemento ou a variante existe na especificação), `atributo` (atributo ou associação de modelo), `regra` (o que pode ser modelado e ligado), `semantica` (comportamento de execução) e `notacao` (marcador ou forma exigida).
- **Seção e linha**: a seção da especificação e a linha do texto extraído do documento formal/2011-01-03.
- **Estado**: `ausente`, `parcial` ou `atendido`, pelo código da `main` de 24/12/2026 (`b1bde5205`). O estado é o título da seção em que a linha está.
- **Falta**: o que precisa existir para o requisito ficar atendido de ponta a ponta.
- **Camadas**: catálogo, validação, interpretador, worker, serviços, contratos, painel e e2e.

## Como as listas foram feitas

1. **Mapa da plataforma**: leitura do catálogo, da validação, do interpretador, do worker, dos serviços e do painel, por elemento do metamodelo do BPMN 2.0, com 3.163 citações de código.
2. **Requisitos**: leitura linha a linha dos capítulos 2, 7, 8, 9, 10, 11 e 13 da especificação, em doze faixas, com 10.376 citações do texto.
3. **Matriz**: cada requisito contra a plataforma, com 8.948 citações de código.

Toda citação (arquivo, linha e trecho) foi conferida por script contra o arquivo citado, sem nenhuma divergência. O script confere o texto citado; a leitura do que cada trecho prova é de quem fez o levantamento, e por isso o primeiro passo de cada parte confere de novo os requisitos dela no código.

As listas duplicam alguns requisitos de propósito: as tabelas de conformidade do capítulo 2 (faixa 01) repetem elementos e atributos que os capítulos seguintes detalham.

## O que fica fora do git

Os arquivos com todas as citações (o mapa, os requisitos e a matriz, em JSON) e o texto extraído da especificação ficam na pasta `tmp/bpmn-13/` do checkout principal, que o git ignora.

## Perguntas em aberto

[Perguntas que o texto da especificação não responde ou responde em parte](./perguntas-em-aberto.md).
