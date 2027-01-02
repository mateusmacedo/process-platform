# Operação assistida, parte 2 (#277): adaptadores da OpenAI e da Anthropic

Issue: [#277](https://github.com/mateusmacedo/process-platform/issues/277) | Mãe: [#275](https://github.com/mateusmacedo/process-platform/issues/275) | Pontos: 8 | Prioridade: P1 | Depende de: parte 1 | Libera: parte 7 | Plano geral: [GH-275-operacao-assistida.md](../GH-275-operacao-assistida.md)

O escopo e os critérios de aceite estão na issue. Aqui ficam a evidência, os passos e os riscos.

## Estado atual, com a evidência (29/12/2026)

- **Definição do mantenedor**: a abstração é nossa, por porta e adaptadores, um adaptador por fornecedor, e fica em cima do LangChain4j. Nada próprio faz o papel da biblioteca. A porta e os adaptadores ficam numa lib só, em `packages/`, usada também pelos agentes operadores.
- **LangChain4j**: o BOM do Quarkus 3.40.1.2 (`quarkus-langchain4j-bom`, no Maven Central) traz `quarkus-langchain4j` 1.13.4 e `langchain4j` 1.19.3, com os módulos da OpenAI e da Anthropic. As últimas versões publicadas são `langchain4j` 1.25.1 e `quarkus-langchain4j` 2.1.0.CR1. Nenhum é dependência do repositório hoje.
- **Esquema da OpenAI**: todos os campos obrigatórios, `additionalProperties: false` em todo objeto, raiz que é objeto e não união, até 10 níveis e 5.000 propriedades. Recursão é aceita.
- **Esquema da Anthropic**: sem mínimo, máximo nem múltiplo, e sem esquema recursivo. A resposta pode parar por recusa, por tamanho ou por falha ao seguir o esquema.
- **Pontos a provar na biblioteca**: a documentação dela não lista a Anthropic na resposta por esquema, embora o módulo `langchain4j-anthropic` tenha as classes de formato de saída; e a extensão do Quarkus usa `temperature` 0.7 por padrão, que os modelos atuais da Anthropic recusam.
- **Modelos em prova** (US$ por milhão de tokens, entrada e saída): `claude-sonnet-5-6` 2 e 10; `gpt-6.2-sol` 2 e 10. São os dois mais baratos, um por fornecedor, com o teto de US$ 20 na prova (decisão do mantenedor, entrada 25 do [relatório](../GH-275-relatorio-de-decisoes.md)).
- **Retenção**: a OpenAI guarda registros de monitoramento por até 30 dias, não treina com dados da API e, na Responses API, só deixa de guardar a resposta com `store: false`. O `claude-opus-5-6` exige retenção de 30 dias. A regra de treino da Anthropic não foi apurada.
- **Segredo**: a leitura de um segredo tem exemplo em `apps/backend/process/src/main/java/dev/processplatform/process/adapters/out/persistence/SecretsManagerConnectionSecrets.java`.
- **Não conferido**: se a função do Floci sai para a internet e quanto tempo leva uma geração.

## Passos

- [x] 2.1 Receber do mantenedor as chaves, gravadas por ele no Secrets Manager do ambiente, e o teto de gasto da prova. Pronto quando os segredos existem e o teto está no relatório. **Registro (31/12/2026)**: as duas chaves foram gravadas pelo mantenedor no Secrets Manager do Floci às 11:22, conferidas só pela versão (entrada 165); vencem em 30/01/2027. Teto da prova: US$ 20.
- [x] 2.2 Casos de avaliação com dados sintéticos: as intenções das partes 3 a 6 e as falhas (instrução embutida, pedido ambíguo e dado inexistente). Pronto quando cada caso tem a saída esperada e roda no adaptador determinístico. **Registro (31/12/2026)**: 53 testes dos casos passaram, sem falha; o julgamento está na decisão 176.
- [x] 2.3 Suíte de contrato da porta, na lib de inferência, uma só para todos os adaptadores. Pronto quando ela passa no determinístico.
- [x] 2.4 Dependência: o LangChain4j na lib de inferência, só na parte dos adaptadores, com o empacotamento decidido pela evidência (a extensão do Quarkus do BOM ou os módulos puros), os locks e o `gradle/verification-metadata.xml` regenerados. Pronto quando o serviço compila, inclusive no build nativo, e a escolha está no relatório. **Registro (31/12/2026)**: na `main`, com locks, checksums e a escolha no relatório. Build nativo provado: o consumidor em 12 min 46 s (pico de 4,13 GB) e a API em 16 min 59 s (pico de 4,15 GB, 107 MB o arquivo), os dois com 3 GB para o compilador (decisão 183).
- [x] 2.5 O adaptador da OpenAI e o da Anthropic, na lib de inferência, atrás da porta, cada um em cima do LangChain4j e especializado para o fornecedor dele, com os estados de recusa, resposta cortada e saída fora do esquema. Pronto quando a suíte de contrato passa nos três adaptadores e nenhum deles fala direto com a API ou com o SDK do fornecedor.
- [x] 2.6 Avaliação dos modelos nos mesmos casos: fidelidade ao contrato, custo e latência, por fornecedor e modelo. Pronto quando a tabela está no relatório, com o gasto total, e o mantenedor escolheu os modelos.
- [x] 2.7 Ambiente: build nativo, saída da função do Floci e tempo real de geração. Pronto quando as três medidas estão no Registro.
- [x] 2.8 Observabilidade: fornecedor, versão do modelo, tokens, custo e tempo na linha da sugestão; span da chamada, sem conteúdo; medida de erros e limites. Pronto quando cada sinal tem teste.
- [x] 2.9 Guia: como entra um fornecedor novo (um adaptador novo sobre a mesma porta, com o módulo dele no LangChain4j) e o que cada fornecedor retém. Pronto quando as checagens de texto passam.
- [ ] 2.10 Checagens locais, PR em rascunho, esteira verde e merge. Pronto quando a #277 fecha com a prova de cada critério.

## Riscos e o que conferir

- **Contrato comum**: a lista de operações precisa caber nos dois subconjuntos de esquema. A forma plana, com campo vazio permitido, é a proposta; a prova decide.
- **O que a biblioteca não cobrir**: configurar, subir a versão ou levar ao mantenedor. Nenhum adaptador contorna a biblioteca falando direto com o fornecedor.
- **Versão fixada pelo BOM**: o `langchain4j` 1.19.3 pode não conhecer os modelos atuais. Subir a versão fora do BOM é dependência nova, a apresentar antes.
- **Gasto**: a prova custa dinheiro de verdade. Cada rodada tem o custo registrado, e o teto não é ultrapassado sem novo aval.
- **Retenção**: o que cada fornecedor guarda vai ao guia antes do piloto, com a regra de treino da Anthropic apurada.
