# ADR 0064: Importação de contratos e atividade guiada pela operação

- **Status**: Aceito
- **Data**: 2026-12-27

## Contexto

O processo já declara interfaces, operações e mensagens ([ADR 0057](./0057-eventos-mensagens-sinais-erros-e-escalacoes.md)), e o bloco escolhe a operação. Mas a chamada era montada à mão na requisição HTTP: a pessoa repetia método, caminho e corpo em cada bloco, a resposta voltava como texto, e nada ligava os campos da mensagem ao serviço. Quem já tem o contrato do serviço (OpenAPI, WSDL, coleção do Postman ou um exemplo da mensagem) precisava digitar tudo de novo.

## Decisão

1. **O contrato importado fica no documento do processo**, separado da interface. `serviceContracts` guarda a origem e um vínculo por operação; `implementationRef`, da interface e da operação, aponta para ele; `endPoints` é o `EndPoint` do BPMN, com a conexão do workspace.
2. **O vínculo tem um transporte só (HTTP ou SOAP)** e diz apenas onde cada campo da mensagem vai, inclusive os de dentro de um objeto ou de uma lista. No SOAP, cada nível tem a sua parte. A leitura recusa membro desconhecido em cada nível, o que deixa sem lugar um valor, um exemplo ou um segredo do arquivo.
3. **O catálogo ganha a atividade guiada pela operação** (`contract: "operation"`), sem campos próprios: a entrada, a saída e os erros são os da operação que o bloco escolheu. São duas, `http.operation.v1` e `soap.call.v1`, e a `http.request.v1` não muda.
4. **A versão compilada leva a chamada pronta em cada etapa**, com o código do erro já resolvido. O conector não lê o documento.
5. **Vale a conexão do bloco.** A do ponto de acesso é a sugerida, e a diferença entre as duas é aviso.
6. **O `process` lê o arquivo e propõe; ele não guarda o arquivo, não busca nenhum endereço citado nele e não grava nada.** Quem grava é o rascunho, depois da escolha da pessoa.
   - O texto é lido uma vez, com limite de tamanho (2 MB), de profundidade (100 níveis) e de itens (400.000, com as repetições do YAML já abertas).
   - A biblioteca de OpenAPI (`smallrye-open-api-core`, que o Quarkus já traz) recebe um resumo do documento, só com o que a importação usa, porque ela reescreve o esquema do 3.0 e registra em log trechos do arquivo. A leitura usa só a parte da biblioteca que lê o documento: a entrada comum leva junto o varredor de anotações, que impede a montagem do executável nativo.
   - O Swagger 2.0 é convertido em OpenAPI 3.0 pela `swagger-parser-v2-converter` e segue pelo mesmo leitor. As partes dela que buscam arquivo ou endereço ficam fora do serviço, e a referência para fora do arquivo nunca é seguida. Ela acrescenta 11 bibliotecas. As classes que o Jackson lê por reflexão são declaradas para o executável nativo.
   - O WSDL 1.1 é lido por duas bibliotecas, sobre a mesma árvore XML, aberta uma vez, sem `DOCTYPE` e sem acesso externo: a `wsdl4j` lê as mensagens e os vínculos, e a `xmlschema-core` (Apache), os tipos. A `wsdl4j` cria as classes dela pelo nome, e por isso elas são declaradas para o executável nativo. A exceção de uma biblioteca nunca segue como causa, porque cita o arquivo.
   - O que o arquivo tem e a chamada não leva vira aviso. O que é obrigatório e não cabe impede a escolha da operação, com o motivo.
   - O YAML que repete um trecho com outra repetição dentro é recusado, com a linha: a biblioteca perderia o conteúdo sem avisar.
7. **O processo sem contrato importado tem o mesmo documento e o mesmo hash.** Não há semântica nova.

## Consequências

- **Ganhos**: importar um serviço preenche o bloco, a resposta volta com os campos que os blocos seguintes usam, e a validação aponta o campo sem lugar antes de publicar.
- **Custos e riscos**: reimportar muda o hash, porque o contrato faz parte da versão. Um `Fault` de servidor (`Server` ou `Receiver`) é efeito incerto, como o 5xx do HTTP. Título, descrição e caminho do arquivo são levados à tela: um segredo escrito neles aparece para quem trouxe o arquivo, e não vai ao log. No container, um arquivo no limite ocupa a linha de execução do pedido.
- **Gatilho de revisão**: serviço em `rpc/literal`; autenticação que a conexão não cobre (OAuth 2 com credencial de cliente, certificado); a leitura do contrato fora da Lambda.

## Alternativas consideradas

- **Montar a chamada por expressão na `http.request.v1`**: não pede código no conector, mas a resposta volta como texto que nenhuma expressão lê, o erro declarado vira só `http_client_error`, e uma aspa num dado quebra o JSON montado à mão. Não serve ao SOAP.
- **Estender a `http.request`**: obrigaria a uma `v2`, porque a versão da atividade faz parte do documento publicado, e continuaria sem estrutura na saída.
- **Ler o WSDL com o Apache CXF ou com o Axis2**: trazem o cliente e o gerador de código, que a plataforma não usa, porque quem chama o serviço é o conector em Go.
- **Guardar o arquivo importado**: levaria exemplos e segredos de terceiros para o armazenamento da plataforma, sem uso depois da importação.
