package com.moepus.byepregen.integration.forge;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraftforge.fml.loading.LoadingModList;
import net.minecraftforge.fml.loading.moddiscovery.InvalidModFileException;
import net.minecraftforge.forgespi.language.IModFileInfo;
import net.minecraftforge.forgespi.language.IModInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ForgeConfigConflicts {
    private static final Logger LOGGER = LoggerFactory.getLogger(ForgeConfigConflicts.class);

    private ForgeConfigConflicts() {
    }

    public static Map<String, Set<String>> read() {
        Map<String, Set<String>> conflicts = new LinkedHashMap<>();
        for (IModFileInfo file : LoadingModList.get().getModFiles()) {
            readFile(file, conflicts);
        }
        return conflicts;
    }

    private static void readFile(IModFileInfo file, Map<String, Set<String>> conflicts) {
        List<String> modIds = file.getMods().stream().map(IModInfo::getModId).toList();
        Object metadata;
        try {
            metadata = file.getConfig().getConfigElement("byepregen").orElse(null);
        } catch (InvalidModFileException exception) {
            // Forge rejects arrays of TOML tables through getConfigElement.
            LOGGER.warn("Ignoring invalid byepregen metadata from mods {}: expected a table", modIds);
            return;
        }
        if (metadata == null) {
            return;
        }
        if (!(metadata instanceof Map<?, ?> table)) {
            LOGGER.warn("Ignoring invalid byepregen metadata from mods {}: expected a table", modIds);
            return;
        }
        Object value = table.get("conflict");
        if (value == null) {
            return;
        }
        if (!(value instanceof List<?> paths)) {
            LOGGER.warn("Ignoring invalid byepregen.conflict from mods {}: expected an array of config paths", modIds);
            return;
        }
        for (Object entry : paths) {
            if (entry instanceof String path) {
                conflicts.computeIfAbsent(path, key -> new LinkedHashSet<>()).addAll(modIds);
            } else {
                LOGGER.warn("Ignoring non-string byepregen.conflict entry {} from mods {}", entry, modIds);
            }
        }
    }
}
