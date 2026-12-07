package com.javadocassistant.evaluation.answers;

import java.lang.module.ModuleDescriptor;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dit si un nom simple est celui d'un type public du JDK (paquets exportés des modules {@code java.*}) : un
 * symbole introuvable qui en est un signale un import oublié, pas une classe jamais définie.
 */
final class JdkTypes {

    private static final List<String> PACKAGES = ModuleLayer.boot().modules().stream()
            .filter(module -> module.getName().startsWith("java."))
            .flatMap(module -> module.getDescriptor().exports().stream()
                    .filter(export -> !export.isQualified())
                    .map(ModuleDescriptor.Exports::source))
            .sorted()
            .toList();

    private static final Map<String, Boolean> CACHE = new ConcurrentHashMap<>();

    private JdkTypes() {
    }

    static boolean exists(String simpleName) {
        return CACHE.computeIfAbsent(simpleName, JdkTypes::lookup);
    }

    private static boolean lookup(String simpleName) {
        if (simpleName.isEmpty() || !Character.isUpperCase(simpleName.charAt(0))) {
            return false; // variable ou méthode : jamais un type du JDK
        }
        var loader = ClassLoader.getPlatformClassLoader();
        for (String pkg : PACKAGES) {
            try {
                Class.forName(pkg + "." + simpleName, false, loader);
                return true;
            } catch (ClassNotFoundException | LinkageError ignored) {
                // pas dans ce paquet
            }
        }
        return false;
    }
}
