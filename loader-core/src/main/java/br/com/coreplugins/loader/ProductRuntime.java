package br.com.coreplugins.loader;

import br.com.coreplugins.protocol.Protocol;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Carrega, habilita e descarrega os produtos de uma plataforma. */
public interface ProductRuntime {

    /** O servidor já tem alguma pasta de produto gerada pelo loader? (false = instalação nova do corePlugins) */
    boolean hasGeneratedFolders();

    /** Aplica o resultado de uma autenticação: habilita o liberado, desabilita o revogado, avisa sobre versões novas. */
    void reconcile(List<Protocol.Grant> grants, Map<String, byte[]> jars);

    boolean isLoaded(String id);

    boolean isSameVersion(Protocol.Grant grant);

    Collection<String> describe();

    void disableAll(String reason);
}
