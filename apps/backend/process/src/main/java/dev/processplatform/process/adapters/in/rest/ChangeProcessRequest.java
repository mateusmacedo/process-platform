package dev.processplatform.process.adapters.in.rest;

/**
 * O que muda na definição; o campo que falta fica como está, e a descrição
 * vazia a limpa.
 */
public record ChangeProcessRequest(String name, String description) {
}
