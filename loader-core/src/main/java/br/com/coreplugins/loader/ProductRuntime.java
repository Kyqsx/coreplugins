package br.com.coreplugins.loader;

import br.com.coreplugins.protocol.Protocol;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface ProductRuntime {
   boolean hasGeneratedFolders();

   void reconcile(List var1, Map var2);

   boolean isLoaded(String var1);

   boolean isSameVersion(Protocol.Grant var1);

   Collection describe();

   void disableAll(String var1);
}
