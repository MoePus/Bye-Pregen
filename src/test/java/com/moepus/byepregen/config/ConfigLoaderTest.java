package com.moepus.byepregen.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.moepus.byepregen.ConfigFlag;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class ConfigLoaderTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void createsMissingConfigWithCanonicalDefaultsAndComments() throws IOException {
        Path path = this.temporaryDirectory.resolve("config").resolve("byepregen.toml");

        Config config = new ConfigLoader(path).load();
        String output = Files.readString(path, StandardCharsets.UTF_8);

        assertTrue(config.worldgen().arena().enabled());
        assertTrue(config.worldgen().arena().densityColumnCompiler());
        assertTrue(config.worldgen().placedFeatures().memoizedDiskPlan());
        assertTrue(config.worldgen().placedFeatures().localOptimizations());
        assertFalse(ConfigFlag.FAST_TREE_SETS.isEnabled(config));
        assertTrue(config.worldgen().misc().flatCacheAccess());
        assertTrue(config.worldgen().misc().paletteLock());
        assertTrue(ConfigFlag.POST_PROCESSING.isEnabled(config));
        assertFalse(config.chunkSaving().gcFreeWorldgen());
        assertTrue(output.contains("[worldgen.arena]"));
        assertTrue(output.contains("[worldgen.misc]"));
        assertEquals(16, output.lines().filter(line -> line.endsWith("= \"Default\"")).count());
        assertEquals(16, output.lines().map(String::strip)
                .filter(line -> line.equals("# Default: True") || line.equals("# Default: False"))
                .count());
        assertTrue(output.contains("# Default: True"));
        assertTrue(output.lines().map(String::strip)
                .anyMatch(line -> line.equals("# Serializes eligible chunks directly to compressed NBT bytes instead of building")));
        assertTrue(output.contains("# Compatibility on Minecraft 1.20.1 is very limited."));
        assertTrue(output.contains("# when C2ME or one of its ports is installed."));
        assertTrue(output.contains("# Compiles final-density graphs"));
        assertTrue(output.contains("# All options in this file are read at startup and require a game restart."));
        assertTrue(output.contains("Performance patches for Minecraft's vanilla block-light and sky-light engines."));
        assertTrue(output.contains("making light"));
        assertTrue(output.contains("# also provide a small improvement to 1% low FPS."));
        assertTrue(output.contains("density-column-compiler = \"Default\""));
        assertTrue(output.contains("fast-tree-sets = \"Default\""));
        assertTrue(output.contains("post-processing = \"Default\""));
    }

    @Test
    void readsNestedValuesAndCanonicalizesDocument() throws IOException {
        Path path = this.temporaryDirectory.resolve("custom.toml");
        Files.writeString(path, """
                # custom comment
                unknown = true

                [worldgen.arena]
                enabled = "False"
                density-column-compiler = "True"
                client = "true"

                [worldgen.surface]
                rule-compiler = true

                biome-cache = false

                [worldgen.placed-features]
                local-optimizations = "false"
                fast-tree-sets = "true"

                [worldgen.misc]
                flat-cache-access = false
                palette-lock = "False"
                post-processing = "False"
                """, StandardCharsets.UTF_8);

        Config config = new ConfigLoader(path).load();
        String firstOutput = Files.readString(path, StandardCharsets.UTF_8);

        assertFalse(config.worldgen().arena().enabled());
        assertFalse(config.worldgen().surface().biomeCache());
        assertFalse(config.worldgen().placedFeatures().localOptimizations());
        assertTrue(ConfigFlag.FAST_TREE_SETS.isEnabled(config));
        assertFalse(config.worldgen().misc().flatCacheAccess());
        assertFalse(config.worldgen().misc().paletteLock());
        assertFalse(ConfigFlag.POST_PROCESSING.isEnabled(config));
        assertFalse(firstOutput.contains("custom comment"));
        assertFalse(firstOutput.contains("unknown ="));
        assertTrue(firstOutput.contains("[lighting.ya]"));
        assertTrue(firstOutput.contains("enabled = \"False\""));
        assertTrue(firstOutput.contains("density-column-compiler = \"True\""));
        assertFalse(firstOutput.contains("client ="));
        assertFalse(firstOutput.contains("rule-compiler"));
        assertTrue(firstOutput.contains("biome-cache = \"False\""));
        assertTrue(firstOutput.contains("local-optimizations = \"False\""));
        assertTrue(firstOutput.contains("fast-tree-sets = \"True\""));
        assertTrue(firstOutput.contains("flat-cache-access = \"False\""));
        assertTrue(firstOutput.contains("palette-lock = \"False\""));
        assertTrue(firstOutput.contains("post-processing = \"False\""));

        new ConfigLoader(path).load();
        assertEquals(firstOutput, Files.readString(path, StandardCharsets.UTF_8));
    }

    @Test
    void replacesWrongTypesAndMissingValuesWithDefaults() throws IOException {
        Path path = this.temporaryDirectory.resolve("wrong-type.toml");
        Files.writeString(path, """
                [worldgen.arena]
                enabled = "not-a-boolean"

                [chunk-saving]
                gc-free-worldgen = false
                """, StandardCharsets.UTF_8);

        Config config = new ConfigLoader(path).load();
        String output = Files.readString(path, StandardCharsets.UTF_8);

        assertTrue(config.worldgen().arena().enabled());
        assertFalse(config.chunkSaving().gcFreeWorldgen());
        assertTrue(config.chunkSaving().retainBuffer());
        assertTrue(output.contains("enabled = \"Default\""));
        assertTrue(output.contains("gc-free-worldgen = \"False\""));
        assertTrue(output.contains("retain-buffer = \"Default\""));
        assertFalse(output.contains("not-a-boolean"));
    }

    @Test
    void leavesInvalidTomlUntouchedAndUsesDefaults() throws IOException {
        Path path = this.temporaryDirectory.resolve("invalid.toml");
        String invalid = "[worldgen.arena\nenabled = false";
        Files.writeString(path, invalid, StandardCharsets.UTF_8);

        Config config = new ConfigLoader(path).load();

        assertTrue(config.worldgen().arena().enabled());
        assertEquals(invalid, Files.readString(path, StandardCharsets.UTF_8));
    }

    @Test
    void ignoresLegacyJson() throws IOException {
        Path json = this.temporaryDirectory.resolve("byepregen.json");
        Path toml = this.temporaryDirectory.resolve("byepregen.toml");
        String legacy = "{\"enableArenaPalette\":false}";
        Files.writeString(json, legacy, StandardCharsets.UTF_8);

        Config config = new ConfigLoader(toml).load();

        assertTrue(config.worldgen().arena().enabled());
        assertTrue(Files.exists(toml));
        assertEquals(legacy, Files.readString(json, StandardCharsets.UTF_8));
    }

    @Test
    void readsAndWritesUtf8Paths() throws IOException {
        Path path = this.temporaryDirectory.resolve("配置.toml");

        assertTrue(new ConfigLoader(path).save(Config.defaults()));
        String output = Files.readString(path, StandardCharsets.UTF_8);
        assertTrue(output.contains("local-optimizations = \"Default\""));
        assertTrue(output.contains("flat-cache-access = \"Default\""));
    }

    @Test
    void reportsWriteFailureAndRemovesTemporaryFile() throws IOException {
        Path directory = Files.createDirectory(this.temporaryDirectory.resolve("directory-target"));

        assertFalse(new ConfigLoader(directory).save(Config.defaults()));
        assertFalse(Files.exists(this.temporaryDirectory.resolve("directory-target.tmp")));
    }
}
