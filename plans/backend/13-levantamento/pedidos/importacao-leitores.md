# Pedido ao agente `importacao-leitores`

Descrição: a porta do importador, os leitores de OpenAPI 3, de exemplo de JSON e de coleção do Postman, a rota e a ponte no BFF (fatias I5, I8 e I9 da issue #186).

Escrito em: 26/12/2026 06:12. Abre depois que o núcleo da importação (`importacao-nucleo`) estiver com commit.

Projeto process-platform. Você trabalha SÓ na worktree isolada em que abriu. Sua camada é a ENTRADA do contrato: ler o arquivo e devolver a proposta. O modelo do vínculo já existe; a execução, o conector e o painel são de outros agentes.

## De onde você parte

Leia INTEIROS, antes de escrever:

- o desenho, `plans/backend/13-partes/01b-importacao-de-contratos.md`: as seções 1, 2, 5, 6.1, 6.2 e 7, as fatias I5, I8 e I9 da seção 8.2 e, na seção 10, as decisões DC-09 a DC-14, DC-20 e DC-23. Vale sempre a opção escolhida nele, inclusive nas marcadas como do mantenedor, menos a escolha de biblioteca do Swagger 2 e do WSDL (DC-15 e DC-16);
- `plans/backend/13-levantamento/retornos/retorno-importacao-nucleo.md`: o JSON do documento e os nomes que ficaram. Onde ele e o desenho divergirem, vale o código;
- no relatório `plans/backend/13-relatorio-de-decisoes.md`, a entrada "Leitor de OpenAPI, medido";
- o conversor de JSON Schema da parte 14 (`JsonSchemaConverter` e vizinhos, em `packages/process-document`) e a rota dele, que é o molde da rota nova;
- `apps/backend/process/AGENTS.md`, `apps/backend/backoffice-bff/AGENTS.md` (se existir), os ADRs 0023, 0035 e 0044 e as rules `services-java`, `services-errors`, `services-go` e `services-bff`;
- a skill `skill-error-handling` de `apps/backend/.agents/skills`.

## Entregue, nesta ordem (grave o retorno a cada item)

1. **A porta e os tipos do núcleo** (seção 5.1), com o caso de uso e a recusa `InvalidContract`.
2. **OpenAPI 3.0 e 3.1**, em YAML e JSON, com `smallrye-open-api-core`. Não dá para medir a leitura sem rodar: escreva o caminho que o desenho recomenda e um teste que prove a árvore que o conversor recebe; quem orquestra roda e devolve o resultado.
3. **A rota**, com a permissão, os limites, os códigos de erro e o OpenAPI do serviço, e a linha dela no BFF.
4. **Exemplo de JSON** e **coleção do Postman** v2.0 e v2.1.
5. **O reconhecimento do formato**, com Swagger 2, WSDL 1.1, WSDL 2.0 e formato desconhecido recusados pelo código certo e com o texto do que fazer.
6. **Documentação**: o `README.md` do `process` (rota, formatos, limites e o que não entra).

Segurança, com teste: nenhuma busca na rede a partir do arquivo (referência externa é recusada ou avisada, como o desenho diz); limite de tamanho, de profundidade e de referência interna repetida (a expansão de referências do YAML incluída); segredo, exemplo e valor padrão do arquivo ausentes da resposta e do log, provado por marca.

Observabilidade, com teste: a linha `INFO` da leitura aceita, com o workspace, o processo, o `requestId`, o formato e as contagens; cada recusa com `code`; o corpo do arquivo ausente do log.

## O que mudou depois que este pedido foi escrito (26/12/2026, 07:02)

O núcleo entrou, e a junção decidiu mais do que o desenho (relatório, entrada "Importação de contratos (#186): junção do núcleo"). O leitor precisa entregar uma proposta que a validação e a leitura do documento aceitem:

- só GET, HEAD, POST, PUT, PATCH e DELETE; operação OPTIONS ou TRACE fica de fora, com aviso;
- falha declarada só entre 400 e 499, sem 408 nem 429; as outras ficam de fora, com aviso;
- membro desconhecido no contrato recusa o documento inteiro: a proposta usa exatamente os nomes que `packages/process-document` lê;
- um campo tem um lugar só, e dois campos não dividem o mesmo lugar (`binding-repeated-place`); o cabeçalho compara sem maiúsculas, e o campo que é o corpo inteiro (nome vazio) não convive com outro campo do corpo. Parâmetros de mesmo nome em lugares diferentes viram campos com ids diferentes;
- cabeçalho reservado (`HttpBinding.isReservedHeader`) fica de fora, com aviso.

A proposta de cada formato é conferida, em teste, contra as regras do núcleo: sem problema de severidade erro quando o arquivo é executável.

Outra sessão trabalha ao mesmo tempo em `packages/process-graph`, em `ServiceBindingRules.java` e no teste `ServiceContractRulesTest.java` do `process`, e no `activity-worker`: não altere nenhum deles.

## Regras

Valem as regras do pedido `plans/backend/13-levantamento/pedidos/importacao-nucleo.md`, seção "Regras", com estas diferenças:

- Arquivos que você pode alterar: `apps/backend/process/`, no `backoffice-bff` só `process_routes.go` e o teste dele, e o seu retorno. NADA em `packages/`: se o conversor precisar mudar, pare no ponto e descreva no retorno.
- `smallrye-open-api-core` e `jackson-dataformat-yaml` já chegam pelo Quarkus: podem ser declarados no `build.gradle` sem versão, e a trava é conferida por quem orquestra. Qualquer outra biblioteca é bloqueio.
- O núcleo do `process` não importa nenhuma das duas: elas ficam no adaptador.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-importacao-leitores.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, no formato que o pedido do núcleo pede: o que mudou em relação ao desenho, cada decisão com as opções, a rota com pedido, resposta e códigos de erro (é o contrato do painel), cada caso de teste, a observabilidade com o exemplo da linha, a revisão de segurança, o texto para o ADR e para o guia, o que não foi testado e a lista de arquivos por projeto. A mensagem final tem no máximo 40 linhas, com o caminho do retorno.
