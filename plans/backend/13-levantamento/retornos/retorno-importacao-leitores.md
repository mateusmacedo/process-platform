# Retorno: a entrada do contrato importado (I5, I8 e I9 da issue #186)

Situação: PARCIAL

Base: `c5d07b6f4`. Os seis itens do pedido estão escritos, com testes. **Nada foi formatado, compilado nem executado**, por regra do pedido: todo comportamento descrito aqui vem da leitura do código, dos fontes das bibliotecas (`-sources.jar` das versões travadas) e da assinatura das classes (`javap`).

Siglas: `PC` é `apps/backend/process/core/src/main/java/dev/processplatform/process/core`; `PA` é `apps/backend/process/src/main/java/dev/processplatform/process`; `PT` é `apps/backend/process/src/test/java/dev/processplatform/process`; `CT` é `PA/adapters/out/contract`; `PD` é `packages/process-document/src/main/java/dev/processplatform/process/document`. "Desenho" é `plans/backend/13-partes/01b-importacao-de-contratos.md`.

## 1. O que quem orquestra precisa fazer

Nesta ordem:

1. `spotlessApply` em `process` e `process-core`: há linhas com mais de 80 colunas em `CT/CallParameters.java:28`, `CT/OperationAnswers.java:42` e mais algumas com 81.
2. `testClasses` dos dois projetos.
3. As travas do Gradle: `build.gradle` ganhou `smallrye-open-api-core` e `jackson-dataformat-yaml`, sem versão. As duas já estavam em `compileClasspath` nas travas do `process`; as do modo container não foram conferidas.
4. Os testes (seção 6).
5. `pnpm nx build process`, que regrava `openapi/openapi.yaml`. Eu escrevi a rota e os esquemas nele à mão, no estilo do gerador, para o teste do BFF e o `GatewayRoutesParityTest` já terem o que ler. Se o gerador escrever diferente, vale o dele.
6. A linha da pasta nova na rule `apps/backend/.agents/rules/services-java.md` (depois da linha 45), que está fora da minha lista. Sem ela, a rule proíbe a pasta: `adapters/out/contract/    leitores do contrato de um serviço externo (OpenAPI, Postman e exemplo de JSON), atrás de uma porta do núcleo`.
7. Os textos da seção 9 (ADR, guias e README do BFF), também fora da lista.

### As suposições mais frágeis, da mais arriscada para a menos, com o teste que decide cada uma

| Suposição                                                                                                                           | Quem decide                                                                                                                               |
| ----------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------- |
| A biblioteca devolve intacto o `$ref` marcador que ponho em cada `schema`, no 3.0 e no 3.1, inclusive com `~1` e `~0`               | `OpenApiContractsTest.givesTheConverterTheSchemaAsItIsInTheFile`                                                                          |
| A configuração vazia (`CT/OpenApiModel.java:57`) não herda o `mp.openapi.*` do serviço, que trocaria título e versão                | `ContractReadingsResourceTest.listsTheOperationsOfTheContract`, dentro do Quarkus                                                         |
| O teto de itens da leitura YAML conta também o que a âncora repete                                                                  | `ContractTextTest.refusesTheAnchorsThatMultiplyTheFile`                                                                                   |
| A proposta escrita pelo `GraphDocument` volta igual e passa na validação                                                            | `Proposals.assertAccepted` em cada formato, e `ContractReadingsResourceTest.answersAProposalThatTheValidationAndTheDraftAccept` pela rota |
| O trecho que a biblioteca registraria em `INFO` não chega ao log                                                                    | `ContractReadingsResourceTest.repeatsNoSecretOfTheFileInTheAnswerNorInTheLog`                                                             |
| O `requestId` está no contexto do log na linha da proposta                                                                          | `ContractReadingsResourceTest.logsTheProposalInCountsWithTheRequest`                                                                      |
| `Schema(nullable = true)` num `JsonNode` sai como `anyOf` com nulo no OpenAPI gerado                                                | `OpenApiResponsesTest.answersTheContractAsTheContractDeclares`, depois do build                                                           |
| A leitura funciona no executável nativo: a biblioteca de OpenAPI, o leitor de XML e o `ConfigProviderResolver` em tempo de execução | nenhum teste meu; só a implantação no Floci                                                                                               |
| 2 MB e 1.000 operações cabem em 256 MB e 29 s (`apps/backend/process/serverless.yml:24` e `:63-64`)                                 | nenhum teste meu; só a medição no Floci                                                                                                   |

## 2. O que mudou em relação ao desenho

- **Objeto e lista** (mensagem de quem orquestra sobre a I10): entram no corpo em JSON e na resposta sem aviso. Lista de valores simples entra também na consulta e no formulário, com o nome repetido. O aviso `structure-not-carried` ficou só para o corpo da falha, como no desenho (linha 784): o processo recebe o código do erro, e não o corpo.
- **Exemplo de JSON com objeto**: o desenho (linhas 36, 48, 430 e 822) avisa que a mensagem seria recusada fora do processo. Isso não vale mais: a entrada externa aceita objeto e lista em `values` (`InboundPayload.java:196-232` do núcleo do `integration`). O exemplo entra sem esse aviso.
- **`ContractProposal`** leva um `Declarations` inteiro, e não só as interfaces (decisão 7).
- **A lista converte as estruturas** e as descarta, para dizer o motivo de cada operação recusada (decisão 9).
- **Âncora do YAML**: o desenho supunha um limite de referências no leitor. O limite dele é por repetição, sem teto do total; o teto é meu, 400.000 itens (`CT/ContractText.java:29`).
- **Swagger 2.0, WSDL 1.1 e WSDL 2.0**: reconhecidos e recusados, como o pedido manda. A leitura deles não está aqui.
- **README do `process`, linhas 100-101** (antes da minha edição), sobre objeto e lista na validação: descreve a regra antiga e é da junção da I10. Não mexi.

## 3. A rota (contrato do painel)

`POST /v1/workspaces/{workspaceId}/processes/{processId}/contract-readings`, permissão `processes:read`, pelo BFF em `/panel-api/...`. Só calcula. O servidor não guarda nada entre as duas chamadas: o painel reenvia o arquivo.

Pedido:

```json
{
  "fileName": "estoque.yaml",
  "content": "openapi: 3.0.3\n...",
  "kind": "contract",
  "operations": ["POST /produtos/{produtoId}/reservas"]
}
```

- `fileName`, `content` e `kind` são obrigatórios e não podem estar em branco. `kind` é `contract` ou `json-example`.
- `operations` pode faltar, ser nulo ou vazio: a resposta é a lista. Com `json-example` ele é ignorado, e a proposta vem na primeira chamada.

Resposta 200, um formato só, com todos os membros sempre presentes. Na lista:

```json
{
  "source": { "format": "openapi", "title": "Estoque", "version": "1.4" },
  "operations": [
    {
      "sourceKey": "POST /produtos/{produtoId}/reservas",
      "name": "Reservar produto",
      "transport": "http",
      "summary": "POST /produtos/{produtoId}/reservas",
      "refusal": null
    }
  ],
  "declarations": null,
  "notices": []
}
```

Na proposta, `operations` vem vazia e `declarations` vem no formato do documento:

```json
{
  "source": { "format": "openapi", "title": "Estoque", "version": "1.4" },
  "operations": [],
  "declarations": {
    "itemDefinitions": [{ "id": "item-in-1" }],
    "messages": [{ "id": "message-in-1", "name": "Reservar produto: pedido" }],
    "errors": [{ "id": "error-1-409", "errorCode": "reservar_produto_409" }],
    "interfaces": [
      { "id": "interface", "name": "Estoque", "implementationRef": "contract" }
    ],
    "endPoints": [{ "id": "endpoint" }],
    "serviceContracts": [
      {
        "id": "contract",
        "name": "Estoque",
        "source": { "format": "openapi", "title": "Estoque", "version": "1.4" },
        "endPointRef": "endpoint",
        "bindings": [
          {
            "id": "binding-1",
            "sourceKey": "POST /produtos/{produtoId}/reservas",
            "transport": "http",
            "http": {
              "method": "POST",
              "path": "/produtos/{produtoId}/reservas",
              "contentType": "application/json",
              "input": [
                { "field": "produtoId", "in": "path", "name": "produtoId" }
              ],
              "output": [{ "field": "reserva", "name": "reserva" }],
              "faults": [{ "errorRef": "error-1-409", "status": 409 }]
            }
          }
        ]
      }
    ]
  },
  "notices": [{ "code": "server-ignored", "path": "", "message": "..." }]
}
```

O segundo exemplo é abreviado: cada item leva a estrutura, e a lista de campos e de avisos é maior. O que o painel precisa saber:

- `source.format` é `openapi`, `postman` ou `json-example`; `source.version` é nulo na coleção e no exemplo.
- `source.title` é o título do arquivo ou, sem ele, o nome do arquivo.
- `operations[].refusal` com texto quer dizer que a operação não pode ser escolhida.
- `notices[].path` vazio é o arquivo inteiro; senão começa pela operação.
- Os ids (`interface`, `contract`, `endpoint`, `item-in-1`...) são só da proposta: o painel dá os dele e resolve o nome que já existe no processo (desenho, linha 522). O ponto de acesso vem sem `connectionId`: a conexão é escolhida na tela.
- O exemplo de JSON traz em `declarations` só a mensagem e a estrutura dela, sem interface, ponto de acesso nem contrato.

| Status | `error.code`                    | Quando                                                                                      |
| ------ | ------------------------------- | ------------------------------------------------------------------------------------------- |
| 400    | `invalid_input`                 | Membro que falta ou em branco, `kind` desconhecido                                          |
| 400    | `contract_format_unknown`       | Nada diz o formato; ou o exemplo não é um objeto JSON com campos                            |
| 400    | `contract_format_not_supported` | Swagger 2.0, WSDL 1.1 e 2.0, outra versão do OpenAPI ou do Postman; o texto diz o que fazer |
| 400    | `contract_not_readable`         | Texto quebrado (com linha e coluna), `DOCTYPE`, mais de 100 níveis ou de 400.000 itens      |
| 400    | `contract_without_operations`   | Nenhuma operação                                                                            |
| 400    | `contract_too_many_operations`  | Mais de 1.000 operações                                                                     |
| 400    | `contract_selection_invalid`    | Mais de 50 escolhidas; ou uma que não existe no arquivo ou não pode ser importada           |
| 401    | sem corpo                       | Sem token                                                                                   |
| 403    | `forbidden`                     | Sem `processes:read`                                                                        |
| 404    | `not_found`                     | O processo não é do workspace                                                               |
| 413    | `contract_too_large`            | Mais de 2 MB (2.097.152 bytes em UTF-8)                                                     |

A ordem das conferências é permissão, processo, tamanho e só então o arquivo (`PC/application/service/ReadContract.java:54-75`).

Códigos de aviso (os do conversor de JSON Schema passam como estão):

| Código                         | Onde nasce                     | Sentido                                                      |
| ------------------------------ | ------------------------------ | ------------------------------------------------------------ |
| `server-ignored`               | `CT/OperationNotices.java:19`  | O endereço do arquivo não é usado; vale o da conexão         |
| `auth-on-connection`           | `CT/ConnectionAuth.java:48`    | Chave, token fixo ou usuário e senha a configurar na conexão |
| `auth-not-covered`             | `CT/ConnectionAuth.java:42`    | Autenticação que a conexão não cobre, como OAuth             |
| `reserved-header-dropped`      | `CT/CallParameters.java:63`    | Cabeçalho escrito pela conexão ou pela plataforma            |
| `cookie-parameter-dropped`     | `CT/OpenApiOperation.java:92`  | Parâmetro em cookie                                          |
| `path-parameter-dropped`       | `CT/CallParameters.java:55`    | Parâmetro de caminho que o caminho não tem                   |
| `structured-parameter-dropped` | `CT/OperationNotices.java:18`  | Objeto ou lista fora do corpo em JSON que a chamada não leva |
| `other-content-type-dropped`   | `CT/OperationNotices.java:17`  | Outro tipo de conteúdo da mesma operação                     |
| `success-response-dropped`     | `CT/OperationAnswers.java:94`  | Segunda resposta de sucesso                                  |
| `default-response-dropped`     | `CT/OperationAnswers.java:113` | Resposta `default`                                           |
| `response-header-dropped`      | `CT/OperationAnswers.java:106` | Cabeçalho da resposta                                        |
| `fault-status-dropped`         | `CT/OperationAnswers.java:119` | Falha fora de 400 a 499, ou 408 e 429                        |
| `structure-not-carried`        | `CT/OperationNotices.java:15`  | O corpo da falha: o processo recebe só o código              |
| `value-dropped`                | `CT/OperationNotices.java:16`  | Postman e exemplo: só nomes e tipos entraram                 |
| `keywords-dropped`             | `CT/OperationNotices.java:44`  | Restrições do esquema que a estrutura não guarda             |
| `field-renamed`                | `CT/OperationNotices.java:51`  | O nome não serve como id de campo, ou se repete              |
| `method-not-supported`         | `CT/FileNotices.java:30`       | `OPTIONS`, `TRACE` e outros métodos ficaram fora da lista    |
| `path-dropped`                 | `CT/OpenApiContracts.java:116` | O caminho inteiro aponta para fora do arquivo                |
| `variable-name-dropped`        | `CT/PostmanRequest.java:84`    | Nome de campo que é uma variável da coleção                  |

## 4. Achados das bibliotecas (lidos nos fontes, não executados)

### SmallRye OpenAPI 4.3.5

O relatório de decisões da entrega já tem uma medição de quem orquestra ("Leitor de OpenAPI, medido"): a biblioteca lê 3.0.3 e 3.1.0, e lê o Swagger 2.0 perdendo o corpo em silêncio. Além disso:

- O construtor `SmallRyeOpenAPI.builder()` lê o arquivo próprio sempre como `Format.YAML` (`SmallRyeOpenAPI.java:601-605`), com a fábrica que repete âncoras e um limite de 3 MiB.
- Ela registra em `INFO`, na categoria `io.smallrye.openapi.runtime.io`, trechos do arquivo: `IoLogging.invalidJsonType` (usado em `ModelIO.java:296`, `:310` e `:358`) e `unparseableJson` (`JsonIO.java:89` e `:107`).
- O esquema do OpenAPI 3.0 é reescrito na leitura (`SchemaIO.java:127-213`): `$ref` com `nullable` vira `anyOf`, `enum` de um valor vira `const` e `allOf` com um só `$ref` vira `$ref` no topo.
- Referência de parâmetro, corpo e resposta não é resolvida sozinha; `setRef` guarda o texto que contém `/` (`BaseModel.java:308-313`).
- O estilo de um campo de formulário (`encoding`) com nome composto se perde sem aviso: o leitor procura o nome em maiúsculas (`ModelIO.java:128-140`), e o enum é `SPACE_DELIMITED`, `PIPE_DELIMITED` e `DEEP_OBJECT`.

### Jackson YAML 2.21.8

- Sem a fábrica que repete âncoras, o alias vira um texto com o nome da âncora (`YAMLParser.java:646-652`).
- `YAMLAnchorReplayingFactory` expande âncora e `<<`, com limite por repetição (9999), mas sem teto do total. O teto do total é o `maxTokenCount` das `StreamReadConstraints`, cobrado em `ParserMinimalBase._updateToken`, por onde os eventos repetidos também passam.
- O segundo documento do arquivo só é recusado com `DeserializationFeature.FAIL_ON_TRAILING_TOKENS`.
- As exceções citam trecho do arquivo: só linha e coluna podem sair.

## 5. Decisões

1. **Uma leitura só do texto.** Opções: (a) a biblioteca lê o texto e o Jackson lê de novo para os esquemas; (b) o Jackson lê o texto, com os limites, e a biblioteca recebe a árvore já tratada. Escolhida: (b). Por quê: os limites de profundidade, de total de itens e de documento único valem para as duas leituras, e a biblioteca nunca vê o que não pode registrar. Fonte: `CT/ContractText.java:31`, `CT/OpenApiModel.java:35`.
2. **O esquema chega ao conversor pela posição na árvore.** Opções: (a) usar o modelo de esquema da biblioteca ou o `toJSON()` dela; (b) trocar cada `schema` por um `$ref` com a posição dele e devolver ao conversor a parte original da árvore. Escolhida: (b), que é o DC-20 do desenho. Por quê: a biblioteca reescreve o esquema 3.0. Fonte: `CT/OpenApiOutline.java:156`, `CT/OpenApiParts.java:100`.
3. **Referência local de parâmetro, corpo e resposta.** Opções: (a) `ModelUtil.dereference`, de pacote interno, que segue um salto só; (b) seguir no modelo, só `#/components/<tipo>/<nome>`, com teto de 10 saltos. Escolhida: (b). Por quê: não depende de pacote interno, e o teto corta o ciclo. Fonte: `CT/OpenApiParts.java:28-90`.
4. **`nullable` do 3.0.** Opções: (a) mudar o conversor, que é de `packages/`; (b) tratar a árvore antes: o campo `nullable` sai do `required` do objeto. Escolhida: (b), como o desenho pede ("vira campo opcional antes da conversão"). Fonte: `CT/OptionalNulls.java:25`.
5. **Âncora do YAML.** Opções: (a) recusar o arquivo com âncora; (b) expandir, com teto do total de itens. Escolhida: (b). Por quê: âncora é YAML válido e comum; o teto responde ao arquivo feito para crescer.
6. **Pasta dos adaptadores.** O desenho manda `adapters/out/contract/`, e a rule `services-java` proíbe pasta fora da lista dela. Opções: (a) `out/contract`; (b) `out/validation`, onde está o vizinho `JsonSchemaStructures`. Escolhida: (a), porque o pedido diz que vale a opção do desenho. As classes têm visibilidade de pacote, e a troca é um rename só. A rule precisa ganhar a linha da seção 1.
7. **O que a proposta é.** O desenho diz `ContractProposal(source, interfaces, notices)`, que não leva mensagens, estruturas, erros nem vínculos. Opções: (a) records próprios, que a rota escreve campo a campo; (b) um `Declarations` do núcleo, com o contrato e um ponto de acesso sem conexão, escrito pelo escritor real do documento (`PD/GraphDocument.java:43`). Escolhida: (b). Por quê: os nomes dos membros saem do mesmo código que os lê, e nenhum fica copiado na rota.
8. **Onde a recusa vive.** Opções: (a) sete códigos novos em `ProcessError.Code`, com uma fábrica cada; (b) a exceção `InvalidContract` do núcleo, com os códigos dela, traduzida pelo `ErrorMapper`. Escolhida: (b), que é o nome que o desenho e o pedido dão. Por quê: os códigos só existem nesta leitura. Fonte: `PA/adapters/in/rest/ErrorMapper.java:49`.
9. **A lista examina a operação inteira.** O desenho diz "sem converter as estruturas" (seção 5.1) e também que a lista mostra o motivo de cada operação que não pode ser escolhida, inclusive "campo obrigatório que não pode ser levado" (linha 452), o que só a conversão diz. Opções: (a) só os motivos que não dependem da estrutura; (b) converter e descartar. Escolhida: (b). Por quê: sem isso a pessoa escolheria a operação e só saberia do motivo na segunda chamada. O custo é limitado por 1.000 operações, conferidas pela contagem antes de examinar. A falha nunca recusa a operação: o corpo dela que não converte só fica sem campos.
10. **Mais de 50 operações escolhidas.** O desenho não dá o código. Opções: (a) `contract_too_many_operations`; (b) `contract_selection_invalid`. Escolhida: (b), porque o erro é da escolha; o outro fica para o arquivo (linha 441 do desenho).
11. **O que a biblioteca recebe.** Opções: (a) a árvore inteira; (b) um resumo com só os membros usados. Escolhida: (b). Por quê: exemplo, valor padrão, extensão e endereço de servidor nem chegam à biblioteca, que registra trechos em log. Fonte: `CT/OpenApiOutline.java`.
12. **Lista na consulta e no formulário.** A chamada só repete o nome do campo. Opções para `explode: false`, `spaceDelimited`, `pipeDelimited`, `deepObject`, objeto, lista de objetos e lista no caminho ou no cabeçalho: (a) recusar a operação sempre; (b) recusar só quando o campo é obrigatório e, no opcional, deixar o campo de fora com o aviso `structured-parameter-dropped`. Escolhida: (b). Por quê: é a regra do desenho para o campo que não pode ser levado (linha 452), e a operação sem um filtro opcional continua útil. O estilo é marcado no resumo, e não lido da biblioteca, porque ela perde alguns estilos sem avisar. Fonte: `CT/OperationConversion.java:191-219`.
13. **Códigos de aviso além dos do desenho.** Opções: (a) um código geral para tudo o que sobra; (b) um por motivo. Escolhida: (b), com `method-not-supported`, `fault-status-dropped`, `structured-parameter-dropped`, `path-parameter-dropped`, `success-response-dropped`, `auth-on-connection`, `path-dropped` e `variable-name-dropped`. Por quê: a pessoa precisa saber o que se perdeu, e o painel agrupa por código.
14. **Autenticação que a conexão cobre.** Opções: (a) um aviso por operação; (b) um por contrato, com o que configurar. Escolhida: (b). Por quê: a conexão é uma por contrato, e 50 avisos iguais escondem os outros. A autenticação que a conexão não cobre continua por operação, porque muda de uma para outra.
15. **`Accept`.** Ele não está na lista de cabeçalhos reservados do núcleo. Opções: (a) virar campo; (b) ficar de fora com aviso. Escolhida: (b). Por quê: o próprio OpenAPI 3 manda ignorar o parâmetro `Accept`, e quem escolhe o tipo da resposta é a chamada. Fonte: `CT/CallParameters.java:62`.
16. **Cabeçalho com nome que o HTTP não aceita.** Opções: (a) descartar com aviso; (b) recusar a operação. Escolhida: (b), mesmo quando opcional. Por quê: é sinal de contrato errado, e a validação do núcleo recusaria o documento.
17. **Parâmetro do caminho não descrito.** Opções: (a) recusar a operação; (b) criar um campo de texto obrigatório. Escolhida: (b). Por quê: sem o campo, o núcleo acusa `binding-path-mismatch`, e o caminho só leva texto.
18. **Cookie obrigatório.** Opções: (a) recusar a operação; (b) deixar entrar com aviso. Escolhida: (b), porque a tabela 5.4 do desenho põe o cookie entre os avisos, sem separar o obrigatório. A discordância fica registrada: a chamada pode falhar em execução.
19. **Mais campos do que a estrutura aceita (30).** Opções: (a) os primeiros do arquivo; (b) os obrigatórios antes. Escolhida: (b). Por quê: na ordem do arquivo, um obrigatório no fim recusaria a operação por causa de opcionais. Fonte: `CT/CallFields.java:103`.
20. **Nomes.** As mensagens são `<operação>: pedido` e `<operação>: resposta`; o erro é `<operação>: <descrição da falha>`, com o código `<operação>_<status>` em minúsculas; o contrato sem título usa o nome do arquivo. Opções: a chave da operação (`POST /...`) como nome; ou o resumo, que uma pessoa lê. Escolhida: a segunda, com número no nome que se repete. Fonte: `CT/ContractNames.java`.
21. **`HEAD`.** Opções: (a) ler o corpo declarado; (b) sem saída. Escolhida: (b), porque a resposta de um `HEAD` não tem corpo.
22. **Duas respostas para o mesmo estado (Postman).** Opções: (a) juntar; (b) valer a primeira. Escolhida: (b), por ser previsível; a leitura das respostas é a mesma nos dois formatos (`CT/OperationAnswers.java`).
23. **Chave repetida na coleção.** Duas requisições podem ter o mesmo método e caminho. Opções: (a) valer a primeira; (b) pôr o nome da requisição na chave de todas as repetidas. Escolhida: (b). Por quê: nenhuma se perde, e a chave não depende da ordem.
24. **Item desabilitado na coleção.** Opções: (a) ignorar; (b) entrar como opcional. Escolhida: (b), porque quem guarda a coleção costuma desligar o filtro que não usou, e ele existe no serviço.
25. **Variável do Postman fora de aspas** (`{"id": {{id}}}`). Opções: (a) recusar o corpo como JSON quebrado; (b) ler como nulo. Escolhida: (b): o campo entra como texto.
26. **`value-dropped`.** Opções: (a) nos três formatos; (b) só no Postman e no exemplo. Escolhida: (b), porque no OpenAPI o conversor já avisa com `keywords-dropped`.
27. **Exemplo que não é objeto, ou vazio.** Opções: (a) `contract_not_readable`; (b) `contract_format_unknown`. Escolhida: (b): o texto é um JSON válido, só não é um exemplo de mensagem.
28. **Formato da resposta.** Opções: (a) dois formatos, um para a lista e um para a proposta; (b) um só, com `declarations` nulo na lista. Escolhida: (b). Por quê: o OpenAPI do serviço não usa resposta com alternativas para o mesmo estado, e o painel lê um tipo só.
29. **`openapi.yaml`.** Opções: (a) deixar para o build; (b) escrever à mão. Escolhida: (b), e o build regrava. Por quê: o teste do BFF e a matriz de permissões leem o arquivo.
30. **Onde a leitura roda.** Opções: (a) na mesma linha de execução do pedido, como a validação e o conversor; (b) numa linha de trabalho. Escolhida: (a), que é o que o serviço já faz: nenhum código do `process` troca de linha de execução. Na Lambda há um pedido por vez. No container, um arquivo grande ocupa o laço de eventos: medir antes de usar o `process` em container.

### Desvios do pedido, a declarar

- Uma troca em `CT/OperationConversion.java` foi feita com `sed -i`, contra a regra de editar só com as ferramentas de edição. O trecho foi relido e está certo.
- As amostras YAML e JSON dos testes e o `openapi.yaml` foram conferidos por um script Python que só analisa a sintaxe, na pasta temporária da sessão. Nenhum código do repositório foi executado.

## 6. Casos de teste

Núcleo (`process-core`):

- `ReadContractTest`: lista para quem só lê processos; propõe as escolhidas; propõe a mensagem do exemplo sem escolha; recusa sem permissão e em processo de outro workspace **sem ler o arquivo**; aceita o maior tamanho e recusa o byte seguinte; conta bytes, e não caracteres; recusa mais de 50.
- `ContractIndexTest`: de 1 a 1.000 operações; nenhuma ou 1.001; operação sem recusa pode ser escolhida.
- `PermissionsTest`: o caso de uso novo entra na lista dos que exigem permissão.

Adaptador (`PT/adapters/out/contract`):

- `OpenApiContractsTest`: lista e proposta do 3.0 e do 3.1; lugar de cada campo; nomes; `nullable`; a árvore que o conversor recebe, idêntica à do arquivo; ida e volta pela validação e pelo documento; ausência do segredo; 16 perdas com o aviso certo; operações recusadas com o motivo; referência externa obrigatória e na falha; **nenhuma chamada a um servidor local citado no arquivo**; métodos e caminhos de fora; nomes iguais em lugares diferentes; corpo que não é objeto; formulário; lista repetida; objeto e lista no corpo; `HEAD`; outras versões; sem operação e com operações demais; o `openapi.yaml` do próprio `process` como contrato real.
- `ContractTextTest`: a mesma árvore em JSON e YAML; marca de ordem dos bytes; âncora repetida; âncoras que multiplicam o arquivo; profundidade no limite e acima; itens demais; arquivo quebrado sem repetir o conteúdo, com linha e coluna.
- `DetectedContractsTest`: Swagger 2.0, WSDL 1.1 e 2.0 com o texto do que fazer; formato desconhecido; XML com entidade externa; XML quebrado sem repetir o conteúdo.
- `JsonExampleContractsTest`: uma mensagem com o nome do arquivo; tipos; lista simples; objetos de uma lista juntados; objeto; campos que não cabem; limite de campos; ausência dos valores; raiz que não é objeto; texto que não é JSON.
- `PostmanContractsTest`: pastas; proposta pelos exemplos; formulário com variável no caminho; ausência dos valores; autenticação; endereço em texto e em partes, nas versões 2.0 e 2.1; chave repetida; variável fora de aspas; requisições recusadas; nomes de cada lugar que guarda segredo; método de fora; outra versão; coleção vazia.

Rota (`PT/adapters/in/rest`):

- `ContractReadingsResourceTest`: lista, inclusive sem `operations`; proposta; exemplo; **a proposta de cada formato vai para `/validations` (nenhum problema de severidade erro) e é gravada no rascunho**; não grava nada; os códigos de recusa do arquivo e da escolha; pedido incompleto; 403; 404; a linha do log com o `requestId`; nenhuma linha própria na lista nem na recusa; segredo ausente da resposta e do log; nomes do arquivo ausentes do log.
- `ErrorMapperTest`: cada código com o status. `PermissionMatrixTest`: a rota na matriz. `OpenApiResponsesTest`: as duas respostas 200 e a 413 contra o contrato versionado.
- BFF, `process_routes_test.go`: a rota na lista, dois caminhos vizinhos recusados e duas recusas repassadas como vieram.

## 7. Observabilidade

- **O que a base já dá**: a linha do pedido, com `requestId`, estado, duração e o `code` da recusa; o span; a duração por rota; a contagem de recusas por código (`packages/rest-errors/src/main/java/dev/processplatform/rest/errors/RefusedRequests.java`). No BFF, a linha e a medida da rota, por ela estar na lista.
- **O que escrevi**: uma linha `INFO`, só na chamada que converte (`PA/adapters/in/rest/ContractReadingsResource.java:93`). Exemplo da mensagem, com o `requestId` em `mdc.requestId`:

```text
Contrato de serviço lido: workspaceId=w-1 processId=p-1 format=openapi operations=12 chosen=3 notices=5 externalReferences=0
```

- `operations` é o total do arquivo; `externalReferences`, as referências para fora dele, que não são buscadas. No exemplo de JSON as três contagens do contrato são zero, porque não há operação.
- A recusa não tem linha própria, para não registrar duas vezes o mesmo fato (rule `error-handling`): o `code` já vai na linha do pedido.
- Onde ver: na pilha local, nos logs do `process`, pelo texto da linha ou pelo `mdc.requestId`. Não conferido na pilha.
- Não há medida nem alerta novos: a recusa já é contada por código.

## 8. Revisão de segurança

| Risco                                        | O que segura                                                                                                                                                                            | Prova                                                                           |
| -------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------- |
| O servidor buscar endereço do arquivo (SSRF) | Nenhum cliente HTTP no adaptador; a biblioteca recebe um resumo sem endereço de servidor; referência que não começa por `#` recusa a operação ou vira aviso (`CT/OpenApiParts.java:73`) | `callsNoAddressOfTheFile`, com um servidor local que conta as chamadas          |
| Entidade externa e `DOCTYPE` em XML          | Leitor sem DTD, sem entidade externa e sem acesso externo (`CT/XmlContracts.java:67-69`)                                                                                                | `opensNoEntityOfAnXmlFile`                                                      |
| Arquivo feito para esgotar a memória         | 2 MB, 100 níveis, 400.000 itens com as âncoras abertas, 1.000 operações contadas antes de examinar, 50 por vez, saltos de referência com teto                                           | `ContractTextTest`, `ReadContractTest`, `refusesTheFileWithTooManyOperations`   |
| Segredo do arquivo na resposta               | Exemplo, valor padrão, extensão e endereço não entram no resumo; do Postman, só nomes e tipos                                                                                           | a marca `s3gr3d0` em cada lugar de cada amostra, na proposta e na rota          |
| Segredo do arquivo no log                    | A linha só tem contagens; a falha da biblioteca não segue como causa; o `toString` do pedido esconde o arquivo; a categoria da biblioteca fica em `WARN` (`application.properties:27`)  | `repeatsNoSecretOfTheFileInTheAnswerNorInTheLog` e `neverLogsTheNamesOfTheFile` |
| Quem não pode ler o processo usar a leitura  | Permissão e processo conferidos antes do arquivo                                                                                                                                        | `ReadContractTest`, 403 e 404 na rota, `PermissionMatrixTest`                   |

O que sobra, sem proteção no código:

- Título, descrição, resumo, nomes de campo e de cabeçalho **são** levados à resposta: um segredo escrito num deles aparece para quem trouxe o arquivo. Não vai ao log.
- Um segredo escrito no caminho da requisição do Postman (`/webhook/<token>`) entra em `path`, na chave da operação e no documento. A coleção não diz que aquilo é segredo. A pessoa vê o caminho na lista antes de escolher; sugiro a tela lembrar disso.
- O corpo aceito pelo BFF é de 5 MiB. O arquivo de 2 MB vai dentro de um JSON, que o aumenta, e a Lambda recebe esse JSON dentro de outro: um arquivo no limite com muitas aspas pode passar do teto antes de chegar ao `process`, e a resposta seria a do BFF ou a do gateway, e não `contract_too_large`. Não medido.

## 9. Textos para fora da minha lista

**ADR** (seção "Leitura do contrato"):

> O `process` lê o contrato e propõe as definições; ele não guarda o arquivo, não busca nenhum endereço citado nele e não grava nada. O texto é lido uma vez, pelo Jackson, com limite de tamanho, de profundidade e de itens, já com as âncoras do YAML abertas. A biblioteca de OpenAPI (`smallrye-open-api-core`, que o Quarkus já traz) recebe um resumo do documento, só com o que a importação usa, porque ela reescreve o esquema do 3.0 e registra em log trechos do arquivo. O esquema de cada campo vai ao conversor de JSON Schema como está no arquivo, pela posição dele. A proposta é um conjunto de definições do próprio grafo, escrito pelo mesmo código que escreve o documento, com o ponto de acesso sem conexão. O que o arquivo tem e a chamada não leva vira aviso; o que é obrigatório e não cabe impede a escolha da operação. Swagger 2.0 e WSDL são reconhecidos e recusados por esta leitura, com o texto do que fazer.

**`docs/guides/backoffice-api.md`**, linha nova na tabela, depois de "Conversão de JSON Schema":

> Importação de contrato: serviço `process`: `POST .../processes/{processId}/contract-readings` recebe o texto do arquivo (`fileName`, `content`, até 2 MB, e `kind`, `contract` ou `json-example`). Sem `operations`, devolve as operações do contrato; com as chaves escolhidas, até 50, devolve em `declarations` a proposta no formato do documento, e nos dois casos os avisos (`notices`). Não grava nada: quem grava é o rascunho. As recusas têm códigos próprios (`contract_...`), na seção "Importar o contrato de um serviço" do README do `process`.

**`docs/guides/permissoes-por-rota.md`**, depois da linha de `/validations` (137):

> `POST`, `/processes/{processId}/contract-readings`, `processes:read`, 403 `forbidden`, "Idem"

**`apps/backend/backoffice-bff/README.md:66`**, junto das rotas do processo:

> `POST /processes/{processId}/contract-readings` (a leitura do contrato de um serviço externo, que devolve as operações ou a proposta de definições, sem gravar nada)

**Painel e e2e**: os textos dos sete códigos `contract_...` em `shared/api/process-errors.ts` (o serviço já manda a mensagem em português) e a rota no `process` simulado do e2e.

## 10. O que não foi testado

- Nada foi compilado, formatado nem executado.
- O executável nativo, a memória e o tempo com um arquivo no limite.
- As travas do Gradle e o `openapi.yaml` regerado.
- A linha do log e o `code` da recusa na pilha local de observabilidade.
- Contrato real de terceiro: a única amostra real nos testes é o OpenAPI do próprio `process`. O do serviço de teste (`infra/local/sample-stock`), citado por quem orquestra, não entrou.
- O corpo no limite passando pelo BFF e pelo gateway.

## 11. Arquivos

`apps/backend/process`, novos:

- `PC/domain/model/`: `ContractFile`, `ContractIndex`, `ContractNotice`, `ContractOperation`, `ContractProposal`, `ContractReading`, `InvalidContract`.
- `PC/domain/port/out/ServiceContracts` e `PC/application/service/ReadContract`.
- `CT/`: `CallFields`, `CallParameters`, `CallPath`, `ConnectionAuth`, `ContractDeclarations`, `ContractNames`, `ContractText`, `DetectedContracts`, `ExternalReferences`, `FileNotices`, `JsonExampleContracts`, `JsonExampleSchema`, `MediaTypes`, `OpenApiContracts`, `OpenApiModel`, `OpenApiOperation`, `OpenApiOutline`, `OpenApiParts`, `OpenApiSecurity`, `OperationAnswers`, `OperationConversion`, `OperationNotices`, `OperationRefused`, `OperationSelection`, `OptionalNulls`, `PostmanAddress`, `PostmanAuth`, `PostmanContracts`, `PostmanNames`, `PostmanRequest`, `RequiredFields`, `SchemaParts`, `ServiceDescription`, `ServiceOperation`, `XmlContracts`.
- `PA/adapters/in/rest/`: `ContractReadingRequest`, `ContractReadingResponse`, `ContractReadingsResource`.
- Testes: no núcleo, `ReadContractTest`, `FakeContracts` e `ContractIndexTest`; em `PT/adapters/out/contract/`, `ContractFiles`, `Proposals`, `OpenApiContractsTest`, `ContractTextTest`, `DetectedContractsTest`, `JsonExampleContractsTest` e `PostmanContractsTest`; em `PT/adapters/in/rest/`, `ContractReadingsResourceTest`.

`apps/backend/process`, alterados: `README.md`, `build.gradle`, `serverless.yml`, `openapi/openapi.yaml`, `src/main/resources/application.properties`, `PA/config/UseCases.java`, `PA/adapters/in/rest/ErrorMapper.java`, e os testes `PermissionsTest` (núcleo), `ErrorMapperTest`, `OpenApiResponsesTest` e `PermissionMatrixTest`.

`apps/backend/backoffice-bff`, alterados: `cmd/backoffice-bff/process_routes.go` e `cmd/backoffice-bff/process_routes_test.go`.

Nada em `packages/`, `docs/`, `infra/` nem no painel. Nenhum commit.
