package com.afarm.manager;

import com.afarm.AFarm;
import com.afarm.utils.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class ConfigManager {

    private static final String DEFAULT_PREFIX = "<dark_gray>[<gradient:#56AB2F:#A8E063>aFarm</gradient><dark_gray>]<white> ";

    private final AFarm plugin;
    private FileConfiguration config;
    private FileConfiguration messages;
    private String rawPrefix;
    private String prefix;
    private boolean smallCaps;

    public ConfigManager(AFarm plugin) {
        this.plugin = plugin;
        loadValues();
        loadMessages();
    }

    public void reload() {
        plugin.reloadConfig();
        loadValues();
        loadMessages();
    }

    private void loadValues() {
        config = plugin.getConfig();
        smallCaps = config.getBoolean("small-caps.enabled", true);
        rawPrefix = config.getString("prefix", DEFAULT_PREFIX);
        prefix = translate(rawPrefix);
    }

    private void loadMessages() {
        File messagesFile = new File(plugin.getDataFolder(), "messages.yml");
        if (!messagesFile.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        messages = YamlConfiguration.loadConfiguration(messagesFile);
        // Mescla automaticamente chaves novas do JAR em messages.yml já existente no servidor
        try (InputStream stream = plugin.getResource("messages.yml")) {
            if (stream != null) {
                YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
                        new InputStreamReader(stream, StandardCharsets.UTF_8));
                messages.setDefaults(defaults);
                messages.options().copyDefaults(true);
                messages.save(messagesFile);
            }
        } catch (IOException e) {
            plugin.getLogger().warning("Falha ao mesclar defaults do messages.yml: " + e.getMessage());
        }
    }

    public boolean isSmallCaps() { return smallCaps; }
    public String getRawPrefix() { return rawPrefix; }
    public String getPrefix() { return prefix; }

    public String getRawMessage(String path) {
        return messages.getString(path, "&cMensagem não encontrada: &f" + path)
                .replace("%prefix%", rawPrefix);
    }

    public Component getComponent(String path, String... placeholders) {
        String msg = getRawMessage(path);
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            msg = msg.replace("%" + placeholders[i] + "%", placeholders[i + 1]);
        }
        return toComponent(msg);
    }

    public Component toComponent(String text) {
        return TextUtil.toComponent(text, smallCaps);
    }

    public String translate(String text) {
        return TextUtil.toLegacy(text, smallCaps);
    }

    public void msg(CommandSender sender, String path) {
        sender.sendMessage(getComponent(path));
    }

    public void msg(CommandSender sender, String path, String... placeholders) {
        sender.sendMessage(getComponent(path, placeholders));
    }
}
