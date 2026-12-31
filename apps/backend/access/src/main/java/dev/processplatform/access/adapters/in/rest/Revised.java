package dev.processplatform.access.adapters.in.rest;

/** A resposta de um registro só, que sai com a revisão no {@code ETag}. */
interface Revised {

  long revision();
}
