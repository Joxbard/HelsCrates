package com.helscrates.config;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.util.Collections;
import java.util.Map;

public final class CrateDefinitions {
    private static final Logger LOGGER = LogUtils.getLogger();

    private CrateDefinitions() {}

    /** Reloads from disk and replaces the in-memory map. */
    public static Map<String, CrateDefinition> reload() {
        Map<String, CrateDefinition> defs = CrateConfigLoader.hotReload();
        LOGGER.info("CrateDefinitions reloaded. Loaded {} crate(s).", defs.size());
        return defs;
    }

    /** Gets a crate definition by SANITIZED base id. */
    public static CrateDefinition get(String crateId) {
        if (crateId == null) return null;
        return CrateConfigLoader.getCrateDefinition(crateId);
    }

    /** Returns a snapshot copy of all definitions. */
    public static Map<String, CrateDefinition> all() {
        Map<String, CrateDefinition> defs = CrateConfigLoader.getAllCrateDefinitions();
        return defs != null ? defs : Collections.emptyMap();
    }
}