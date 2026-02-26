package com.helscrates.reward;

import com.google.gson.JsonObject;
import com.helscrates.api.RewardType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public class CommandRewardType implements RewardType {
    private final String command;
    private final String displayText;
    private final int weight;
    private final boolean guaranteed;

    public CommandRewardType(JsonObject json) {
        this.command = json.has("command") ? json.get("command").getAsString() : "say Hello!";
        this.displayText = json.has("display") ? json.get("display").getAsString() : "Command Reward";
        this.weight = json.has("weight") ? json.get("weight").getAsInt() : 1;
        this.guaranteed = json.has("guaranteed") && json.get("guaranteed").getAsBoolean();
    }

    @Override
    public void grant(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;

        // Replace placeholders first
        String parsed = parsePlaceholders(command, player);

        // performPrefixedCommand expects NO leading "/"
        parsed = stripLeadingSlash(parsed);

        // Run as console (has permissions), but keep player's position/world for selectors if needed
        CommandSourceStack source = server.createCommandSourceStack()
                .withPosition(player.position())
                .withRotation(player.getRotationVector())
                .withLevel(player.serverLevel())
                .withSuppressedOutput(); // remove this if you want to see errors in console/log

        server.getCommands().performPrefixedCommand(source, parsed);
    }

    private static String stripLeadingSlash(String cmd) {
        String s = cmd.trim();
        while (s.startsWith("/")) s = s.substring(1).trim();
        return s;
    }

    private String parsePlaceholders(String text, ServerPlayer player) {
        return text
                .replace("%player%", player.getName().getString())
                .replace("%uuid%", player.getUUID().toString())
                .replace("%x%", String.valueOf((int) player.getX()))
                .replace("%y%", String.valueOf((int) player.getY()))
                .replace("%z%", String.valueOf((int) player.getZ()));
    }

    @Override
    public String getDisplayText() {
        return displayText;
    }

    @Override
    public int getWeight() {
        return weight;
    }

    @Override
    public boolean isGuaranteed() {
        return guaranteed;
    }
}