# Levantamento da entrega 13

Material bruto do levantamento de 24/12/2026 que sustenta o [plano da entrega 13](../13-catalogo-de-nos-bpmn.md): cada afirmação com a citação que a prova. As listas legíveis, por parte, estão em [13-requisitos/](../13-requisitos/README.md).

Fica no repositório por definição do mantenedor (24/12/2026): material de trabalho não fica só em pasta temporária, para não se perder numa falha da máquina.

## O que há aqui

| Pasta ou arquivo             | Conteúdo                                                                                                                                                                                                     | Registros |
| ---------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | --------- |
| `mapa/`                      | O que a plataforma modela e executa, por elemento do metamodelo do BPMN 2.0, com citações de código (arquivo, linha e trecho). Os arquivos `*.prerequisitos.jsonl` trazem as capacidades do motor que faltam | 355       |
| `requisitos/`                | Cada elemento, atributo, regra, semântica de execução, marcador e resposta, extraídos da especificação em doze faixas, com citação do texto                                                                  | 3.493     |
| `matriz/`                    | Cada requisito contra a plataforma: estado, o que falta, camadas, parte de trabalho e citações de código                                                                                                     | 3.055     |
| `especificacao-secoes.jsonl` | Índice das seções da especificação, com a faixa de linhas de cada uma no texto extraído                                                                                                                      | 236       |
| `retornos/`                  | Relatórios dos agentes que fizeram o levantamento e as primeiras implementações, com as decisões de cada um                                                                                                  | -         |
| `pedidos/`                   | O pedido feito a cada agente, gravado antes de o agente abrir (rule `session-continuity`), e o texto do PR em preparo                                                                                        | -         |
| `tools/check_citations.py`   | Confere por programa cada citação contra o arquivo citado                                                                                                                                                    | -         |

As pastas `conferencias/`, `pedidos/` e `retornos/` guardam também o material da sessão que fez as partes 8, 9, 10, 14 e 15, em arquivos com o prefixo da parte.

Os arquivos `.jsonl` têm um registro JSON por linha. Os caminhos de código são relativos à raiz do repositório.

## Como conferir as citações

As citações de código valem para a `main` de 24/12/2026 (commit `8adf06af9`): rode na raiz de um checkout nesse commit.

```bash
python3 -I plans/backend/13-levantamento/tools/check_citations.py . plans/backend/13-levantamento/mapa
python3 -I plans/backend/13-levantamento/tools/check_citations.py . plans/backend/13-levantamento/matriz
```

Em 24/12/2026 o resultado foi 3.192 e 8.948 citações, nenhuma divergente. O conferidor confere o trecho citado; a leitura do que cada trecho prova é de quem fez o levantamento. Depois de cada parte entregue o código muda e as linhas se deslocam: por isso o primeiro passo de cada parte confere de novo os requisitos dela.

As citações de `requisitos/` apontam para o texto extraído da especificação, que não está no repositório (veja abaixo). Com o texto numa pasta, o comando é o mesmo, com essa pasta no lugar do ponto; em 24/12/2026 foram 10.376 citações, nenhuma divergente.

## O que não está aqui

- **O texto da especificação**: "Business Process Model and Notation (BPMN), Version 2.0", documento OMG formal/2011-01-03. O site da OMG recusa o download automático; a cópia usada veio de um espelho público (`https://www.eclipse.org/lists/bpmn-user/pdfZd1wfFS5k6.pdf`), identificada pela folha de rosto, e o texto foi extraído com `pdftotext -layout`. A licença de redistribuição do documento não foi conferida, e por isso ele não foi versionado.
- **O metamodelo**: `resources/bpmn/json/bpmn.json` do repositório `bpmn-io/bpmn-moddle`, no commit `7b5ec9cf2`.
- **Os geradores das listas de `13-requisitos/`**: foram scripts de uso único.
