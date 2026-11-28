package br.com.coreplugins.loader;

import java.io.File;

/**
 * O que o {@link LoaderCore} precisa da plataforma (BungeeCord, Velocity...). Quem implementa é o plugin do loader
 * daquela plataforma.
 */
public interface LoaderPlatform {

    /** {@code bungee} ou {@code velocity}: enviado ao license-server para ele filtrar os produtos. */
    String id();

    String loaderVersion();

    /** Porta pública em que o proxy escuta (é a que entra em IP:porta). */
    int port();

    /** Pasta de estado do loader ({@code plugins/corePlugins}). */
    File stateDir();

    void info(String message);

    void warn(String message);

    void severe(String message);

    /** Executa fora da thread que chamou, para trabalho de rede. */
    void runAsync(Runnable task);

    /**
     * Executa as mudanças de estado (habilitar/desabilitar produtos). Nos proxies não existe "thread principal",
     * então o {@link LoaderCore} serializa essas chamadas; aqui basta executar depois de {@code delaySeconds}.
     */
    Cancellable runLater(Runnable task, long delaySeconds);

    Cancellable runRepeatingAsync(Runnable task, long periodSeconds);

    /** Desliga o proxy. */
    void shutdown();
}
