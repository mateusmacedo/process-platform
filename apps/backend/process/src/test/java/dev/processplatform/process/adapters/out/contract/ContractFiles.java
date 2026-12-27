package dev.processplatform.process.adapters.out.contract;

import dev.processplatform.process.core.domain.model.ContractFile;

/**
 * Contratos de exemplo. {@link #SECRET} está em todo lugar de um arquivo que
 * costuma guardar um segredo: não pode aparecer em resposta nem em log.
 */
public final class ContractFiles {

  public static final String SECRET = "s3gr3d0";

  /** Escolhe a operação dos arquivos {@link #YAML_30} e {@link #JSON_31}. */
  public static final String RESERVE = "POST /produtos/{produtoId}/reservas";

  /** OpenAPI 3.0 em YAML, com parâmetro, corpo e resposta por referência. */
  public static final String YAML_30 = """
      openapi: 3.0.3
      info:
        title: Estoque
        version: 1.4
        description: Fale com s3gr3d0@exemplo.com
      servers:
        - url: https://ana:s3gr3d0@estoque.exemplo.com/v1
      paths:
        /produtos/{produtoId}/reservas:
          parameters:
            - $ref: '#/components/parameters/Produto'
          post:
            summary: Reservar produto
            operationId: reservarProduto
            security:
              - chave: []
            parameters:
              - name: X-Pedido
                in: header
                schema: {type: string}
                example: s3gr3d0
              - name: canal
                in: query
                schema: {type: string, enum: [site, loja]}
            requestBody:
              $ref: '#/components/requestBodies/Reserva'
            responses:
              '201':
                $ref: '#/components/responses/Reservado'
              '409':
                description: Produto sem saldo
                content:
                  application/json:
                    schema: {$ref: '#/components/schemas/Falha'}
              '503': {description: Fora do ar}
              default: {description: Outra falha}
      components:
        securitySchemes:
          chave: {type: apiKey, name: X-Api-Key, in: header}
        parameters:
          Produto:
            name: produtoId
            in: path
            required: true
            schema: {type: string}
        requestBodies:
          Reserva:
            required: true
            content:
              application/json:
                schema: {$ref: '#/components/schemas/Reserva'}
                example: {quantidade: 1, observacao: s3gr3d0}
        responses:
          Reservado:
            description: Reservado
            headers:
              X-Limite: {schema: {type: integer}, example: s3gr3d0}
            content:
              application/json:
                schema:
                  type: object
                  properties:
                    reserva: {type: string, example: s3gr3d0}
        schemas:
          Reserva:
            type: object
            required: [quantidade, observacao]
            properties:
              quantidade: {type: integer, example: 7391}
              observacao: {type: string, nullable: true, default: s3gr3d0}
          Falha:
            type: object
            properties:
              motivo: {type: string}
      x-interno: s3gr3d0
      """;

  /** O contrato de {@link #YAML_30} escrito em Swagger 2.0. */
  public static final String SWAGGER_STOCK = """
      swagger: "2.0"
      info:
        title: Estoque
        version: "1.4"
        description: Fale com s3gr3d0@exemplo.com
      host: ana:s3gr3d0@estoque.exemplo.com
      basePath: /v1
      schemes: [https]
      consumes: [application/json]
      produces: [application/json]
      securityDefinitions:
        chave: {type: apiKey, name: X-Api-Key, in: header}
      paths:
        /produtos/{produtoId}/reservas:
          parameters:
            - $ref: '#/parameters/Produto'
          post:
            summary: Reservar produto
            operationId: reservarProduto
            security:
              - chave: []
            parameters:
              - name: X-Pedido
                in: header
                type: string
                x-example: s3gr3d0
              - name: canal
                in: query
                type: string
                enum: [site, loja]
              - name: corpo
                in: body
                required: true
                schema: {$ref: '#/definitions/Reserva'}
            responses:
              '201':
                $ref: '#/responses/Reservado'
              '409':
                description: Produto sem saldo
                schema: {$ref: '#/definitions/Falha'}
              '503': {description: Fora do ar}
              default: {description: Outra falha}
      parameters:
        Produto:
          name: produtoId
          in: path
          required: true
          type: string
      responses:
        Reservado:
          description: Reservado
          headers:
            X-Limite: {type: integer, x-example: s3gr3d0}
          schema:
            type: object
            properties:
              reserva: {type: string, example: s3gr3d0}
          examples:
            application/json: {reserva: s3gr3d0}
      definitions:
        Reserva:
          type: object
          required: [quantidade, observacao]
          properties:
            quantidade: {type: integer, example: 7391}
            observacao: {type: string, x-nullable: true, default: s3gr3d0}
        Falha:
          type: object
          properties:
            motivo: {type: string}
      x-interno: s3gr3d0
      """;

  /** OpenAPI 3.1 em JSON, com o tipo nulo escrito como lista. */
  public static final String JSON_31 = """
      {"openapi": "3.1.0", "info": {"title": "Estoque", "version": "2.0.0"},
       "paths": {
        "/produtos/{produtoId}/reservas": {
         "post": {
          "operationId": "reservarProduto",
          "parameters": [
           {"name": "produtoId", "in": "path", "required": true,
            "schema": {"type": "string"}}],
          "requestBody": {"content": {"application/json": {
           "schema": {"type": "object", "required": ["quantidade", "nota"],
            "properties": {"quantidade": {"type": "integer"},
             "nota": {"type": ["string", "null"], "examples": ["s3gr3d0"]}}}}}},
          "responses": {"200": {"description": "Reservado", "content": {
           "application/json": {"schema": {"type": "object",
            "properties": {"reserva": {"type": "string"}}}}}}}}}}}
      """;

  /** Coleção do Postman 2.1, com pasta, formulário e segredos nos valores. */
  public static final String POSTMAN_21 = """
      {"info": {"name": "Loja", "schema":
        "https://schema.getpostman.com/json/collection/v2.1.0/collection.json"},
       "auth": {"type": "apikey", "apikey": [
        {"key": "value", "value": "s3gr3d0"}, {"key": "key",
         "value": "X-Loja"}]},
       "variable": [{"key": "senha", "value": "s3gr3d0"}],
       "item": [
        {"name": "Pedidos", "item": [
         {"name": "Criar pedido", "request": {"method": "POST",
           "header": [{"key": "Authorization", "value": "Bearer s3gr3d0"},
            {"key": "X-Canal", "value": "s3gr3d0"}],
           "url": {"raw": "{{base}}/clientes/:cliente/pedidos?origem=s3gr3d0",
            "host": ["{{base}}"], "path": ["clientes", ":cliente", "pedidos"],
            "query": [{"key": "origem", "value": "s3gr3d0"}]},
           "body": {"mode": "raw",
            "raw": "{\\"sku\\": \\"s3gr3d0\\", \\"quantidade\\": 2}"}},
          "response": [
           {"name": "Criado", "code": 201,
            "header": [{"key": "Date", "value": "s3gr3d0"}],
            "body": "{\\"pedido\\": \\"s3gr3d0\\"}"},
           {"name": "Sem estoque", "code": 409, "body": null}]}]},
        {"name": "Entrar", "request": {"method": "POST",
          "auth": {"type": "noauth"},
          "url": "https://ana:s3gr3d0@loja.exemplo.com/{{versao}}/entrar",
          "body": {"mode": "urlencoded", "urlencoded": [
           {"key": "usuario", "value": "ana"},
           {"key": "senha", "value": "s3gr3d0"}]}},
         "response": []}]}
      """;

  public static final String JSON_EXAMPLE = """
      {"numero": 7391, "cliente": "s3gr3d0", "urgente": true,
       "itens": [{"sku": "s3gr3d0", "preco": 10.5}, {"sku": "B"}],
       "etiquetas": ["a", "b"]}
      """;

  public static final String SWAGGER_2 = """
      swagger: "2.0"
      info: {title: Estoque, version: "1"}
      paths: {/produtos: {get: {responses: {'200': {description: ok}}}}}
      """;

  public static final String WSDL_1 = """
      <?xml version="1.0"?>
      <!-- Estoque -->
      <wsdl:definitions xmlns:wsdl="http://schemas.xmlsoap.org/wsdl/"/>
      """;

  public static final String WSDL_2 = """
      <description xmlns="http://www.w3.org/ns/wsdl"/>
      """;

  private ContractFiles() {
  }

  /** O WSDL do serviço de teste, com um segredo no endereço dele. */
  public static String wsdl() {
    return Wsdls.sampleStock().content().replaceFirst("location=\"[^\"]*\"",
        "location=\"https://conta:" + SECRET + "@estoque.exemplo.com\"");
  }

  /** Um WSDL que só as bibliotecas percebem que está quebrado. */
  public static String brokenWsdl() {
    return Wsdls.document(
        "<binding name=\"" + SECRET + "\" type=\"" + SECRET + ":P\"/>")
        .content();
  }

  static ContractFile contract(String content) {
    return new ContractFile("estoque.yaml", content,
        ContractFile.Kind.CONTRACT);
  }

  static ContractFile example(String content) {
    return new ContractFile("pedido-novo.json", content,
        ContractFile.Kind.JSON_EXAMPLE);
  }

  /** Um OpenAPI 3.0 com um caminho só, em YAML numa linha por membro. */
  static ContractFile withPath(String path, String item) {
    return contract("""
        openapi: 3.0.3
        info: {title: Loja, version: "1"}
        paths:
          %s: %s
        """.formatted(path, item));
  }

  /** Um OpenAPI 3.0 com um {@code GET /x} que tem os membros dados. */
  static ContractFile withGet(String members) {
    return withPath("/x", "{get: {" + members + "}}");
  }

  /** Um Swagger 2.0 com um {@code POST} só, em YAML numa linha. */
  static ContractFile withSwaggerPost(String members) {
    return contract("""
        swagger: "2.0"
        info: {title: Loja, version: "1"}
        consumes: [application/json]
        produces: [application/json]
        paths:
          /x: {post: {%s}}
        """.formatted(members));
  }
}
