package br.com.coreplugins.loader;

/** Tarefa agendada que pode ser cancelada (cada plataforma embrulha a sua). */
public interface Cancellable {
    void cancel();
}
