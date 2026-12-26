package dev.processplatform.process.document;

import java.util.Set;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Um esquema com o {@code $ref} e o {@code allOf} já resolvidos.
 *
 * @param members
 *          as palavras-chave juntas, num objeto que não é do arquivo
 * @param references
 *          as referências seguidas para juntá-las
 */
record FlatSchema(ObjectNode members, Set<String> references) {
}
