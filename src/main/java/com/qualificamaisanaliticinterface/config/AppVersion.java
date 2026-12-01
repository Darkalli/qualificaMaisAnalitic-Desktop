package com.qualificamaisanaliticinterface.config;

import java.io.IOException;
import java.lang.module.ModuleDescriptor;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

public final class AppVersion {
    private AppVersion() {
    }

    public static Optional<String> current() {
        String packageVersion = System.getProperty("jpackage.app-version", "").strip();
        if (!packageVersion.isEmpty()) {
            return Optional.of(packageVersion);
        }

        ModuleDescriptor module = AppVersion.class.getModule().getDescriptor();
        if (module != null && module.rawVersion().isPresent()) {
            return module.rawVersion();
        }

        try (var input = AppVersion.class.getResourceAsStream("/app-version.txt")) {
            if (input != null) {
                String version = new String(input.readAllBytes(), StandardCharsets.UTF_8).strip();
                if (!version.isEmpty() && !version.contains("${")) {
                    return Optional.of(version);
                }
            }
        } catch (IOException exception) {
            System.getLogger(AppVersion.class.getName()).log(System.Logger.Level.WARNING,
                    "Não foi possível ler a versão do aplicativo.", exception);
        }
        return Optional.empty();
    }
}
