package br.com.coreplugins.loader;

import java.io.File;

public interface LoaderPlatform {
   String id();

   String loaderVersion();

   int port();

   File stateDir();

   void info(String var1);

   void warn(String var1);

   void severe(String var1);

   void runAsync(Runnable var1);

   Cancellable runLater(Runnable var1, long var2);

   Cancellable runRepeatingAsync(Runnable var1, long var2);

   void shutdown();
}
