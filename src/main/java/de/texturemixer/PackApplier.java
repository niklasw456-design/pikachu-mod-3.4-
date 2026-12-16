package de.texturemixer;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.PackRepository;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.stream.Stream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Erzeugt das Ausgabe-Pack aus der aktuellen Auswahl, aktiviert es ganz oben und lädt die Ressourcen neu. */
public final class PackApplier {
    private PackApplier() {}

    /** Ein Hintergrund-Thread, damit mehrere Anwendungen nacheinander laufen und nie gleichzeitig. */
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "texturemixer-apply");
        t.setDaemon(true);
        return t;
    });

    /**
     * Wie apply(), aber das Ausgabe-Pack wird im Hintergrund gebaut. Nur das Aktivieren und Neuladen
     * läuft danach im Spiel-Thread. So bleibt das Spiel beim Schließen des Menüs flüssig.
     */
    public static void applyAsync() {
        Minecraft client = Minecraft.getInstance();
        Map<String, String> selections = new HashMap<>(MixerConfig.get().selections);
        WORKER.execute(() -> {
            int copied;
            try {
                copied = PackScanner.buildOutput(selections, PackScanner.scan());
            } catch (IOException e) {
                TextureMixerClient.LOGGER.error("Ausgabe-Pack konnte nicht erstellt werden", e);
                return;
            } finally {
                PackScanner.closeCaches();
            }
            final int n = copied;
            final String fp = fingerprint(n);
            client.execute(() -> {
                // Ist das Ausgabe-Pack inhaltlich unverändert (z. B. Auswahl geändert und zurückgestellt), gibt es keinen Ladebildschirm
                if (fp != null && fp.equals(lastApplied())) return;
                activate(client, n);
                saveApplied(fp);
            });
        });
    }

    /** Es gibt Änderungen, die noch nicht angewendet wurden (das Neuladen kommt erst, wenn das ganze Mod-Menü zu ist). */
    public static volatile boolean pending;

    /** Nach dem Schließen eines Mod-Menüs aufrufen: wendet an, sobald das nächste Fenster kein Mod-Menü mehr ist. */
    public static void flush(net.minecraft.client.gui.screens.Screen next) {
        if (!pending) return;
        if (next != null && next.getClass().getName().startsWith("de.texturemixer.gui.")) return;
        pending = false;
        applyAsync();
    }

    private static String applied;

    private static Path stateFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("texturemixer-applied.txt");
    }

    private static String lastApplied() {
        if (applied == null) {
            try {
                Path f = stateFile();
                if (Files.isRegularFile(f)) applied = Files.readString(f).trim();
            } catch (IOException ignored) {
            }
        }
        return applied;
    }

    private static void saveApplied(String fp) {
        applied = fp;
        try {
            if (fp != null) Files.writeString(stateFile(), fp);
        } catch (IOException ignored) {
        }
    }

    /** Prüfsumme über alle Dateien (Pfad und Inhalt) des Ausgabe-Packs; "none" ohne Pack. Null bei Fehler. */
    private static String fingerprint(int copied) {
        if (copied <= 0) return "none";
        try {
            Path out = PackScanner.packsDir().resolve(PackScanner.OUTPUT_NAME);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            List<Path> files;
            try (Stream<Path> w = Files.walk(out)) {
                files = w.filter(Files::isRegularFile).sorted().toList();
            }
            byte[] buf = new byte[65536];
            for (Path f : files) {
                md.update(out.relativize(f).toString().replace('\\', '/').getBytes(StandardCharsets.UTF_8));
                try (InputStream in = Files.newInputStream(f)) {
                    int r;
                    while ((r = in.read(buf)) > 0) md.update(buf, 0, r);
                }
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (Exception e) {
            return null;
        }
    }

    public static void apply() {
        Minecraft client = Minecraft.getInstance();
        int copied;
        try {
            copied = PackScanner.buildOutput(MixerConfig.get().selections, PackScanner.scan());
        } catch (IOException e) {
            TextureMixerClient.LOGGER.error("Ausgabe-Pack konnte nicht erstellt werden", e);
            return;
        } finally {
            PackScanner.closeCaches(); // geöffnete Zip-Dateien freigeben, das Spiel lädt sie gleich selbst
        }
        activate(client, copied);
    }

    private static void activate(Minecraft client, int copied) {
        PackRepository manager = client.getResourcePackRepository();
        manager.reload();
        String id = "file/" + PackScanner.OUTPUT_NAME;

        List<String> before = new ArrayList<>(client.options.resourcePacks);
        manager.removePack(id);
        if (copied > 0) manager.addPack(id);

        // schreibt options.txt und lädt neu, falls sich die Liste geändert hat
        client.options.updateResourcePacks(manager);
        if (before.equals(client.options.resourcePacks)) {
            client.reloadResourcePacks();
        }
    }
}
