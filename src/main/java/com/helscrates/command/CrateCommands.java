package com.helscrates.command;

import com.helscrates.HelsCrates;
import com.helscrates.config.CrateDefinition;
import com.helscrates.config.CrateDefinitions;
import com.helscrates.network.NetworkingHandler;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public class CrateCommands {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("crate")
                .requires(source -> source.hasPermission(0))
                .then(Commands.literal("givekey")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("crate", StringArgumentType.string())
                                .suggests((context, builder) -> {
                                    for (String crateId : HelsCrates.getAllCrateKeys().keySet()) {
                                        builder.suggest(crateId);
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(CrateCommands::giveKey)
                                .then(Commands.argument("player", StringArgumentType.string())
                                        .executes(CrateCommands::giveKeyToPlayer)
                                )
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                        .executes(CrateCommands::giveKeyWithAmount)
                                )
                        )
                )
                .then(Commands.literal("givecrate")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("crate", StringArgumentType.string())
                                .suggests((context, builder) -> {
                                    for (String crateId : HelsCrates.getAllCrateBlocks().keySet()) {
                                        builder.suggest(crateId);
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(CrateCommands::giveCrate)
                        )
                )
                .then(Commands.literal("reload")
                        .requires(source -> source.hasPermission(2))
                        .executes(CrateCommands::reload)
                )
                .then(Commands.literal("list")
                        .executes(CrateCommands::list)
                )
                .then(Commands.literal("preview")
                        .then(Commands.argument("crate", StringArgumentType.string())
                                .suggests((context, builder) -> {
                                    for (String crateId : HelsCrates.getAllCrateBlocks().keySet()) {
                                        builder.suggest(crateId);
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(CrateCommands::preview)
                        )
                )
                .then(Commands.literal("info")
                        .then(Commands.argument("crate", StringArgumentType.string())
                                .suggests((context, builder) -> {
                                    for (String crateId : HelsCrates.getAllCrateBlocks().keySet()) {
                                        builder.suggest(crateId);
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(CrateCommands::info)
                        )
                )
        );

        dispatcher.register(Commands.literal("crates")
                .executes(CrateCommands::list)
        );
    }

    private static int giveKey(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        String crateId = StringArgumentType.getString(context, "crate");

        if (!(source.getEntity() instanceof ServerPlayer player)) {
            source.sendFailure(Component.literal("This command can only be used by a player!"));
            return 0;
        }

        return giveKeyToPlayer(player, crateId, 1, source);
    }

    private static int giveKeyWithAmount(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        String crateId = StringArgumentType.getString(context, "crate");
        int amount = IntegerArgumentType.getInteger(context, "amount");

        if (!(source.getEntity() instanceof ServerPlayer player)) {
            source.sendFailure(Component.literal("This command can only be used by a player!"));
            return 0;
        }

        return giveKeyToPlayer(player, crateId, amount, source);
    }

    private static int giveKeyToPlayer(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        String crateId = StringArgumentType.getString(context, "crate");
        String playerName = StringArgumentType.getString(context, "player");

        ServerPlayer target = source.getServer().getPlayerList().getPlayerByName(playerName);
        if (target == null) {
            source.sendFailure(Component.literal("Player not found: " + playerName));
            return 0;
        }

        return giveKeyToPlayer(target, crateId, 1, source);
    }

    private static int giveKeyToPlayer(ServerPlayer player, String crateId, int amount, CommandSourceStack source) {
        var keyItem = HelsCrates.getCrateKey(crateId);
        if (keyItem == null) {
            source.sendFailure(Component.literal("Unknown crate type: " + crateId));
            return 0;
        }

        for (int i = 0; i < amount; i++) {
            ItemStack keyStack = keyItem.get().createStack();
            boolean added = player.getInventory().add(keyStack);
            if (!added) {
                player.drop(keyStack, false);
            }
        }

        source.sendSuccess(() -> Component.literal("Gave ")
                .append(player.getName())
                .append(" ")
                .append(String.valueOf(amount))
                .append("x ")
                .append(Component.literal(crateId + " key")), false);

        return 1;
    }

    private static int giveCrate(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        String crateId = StringArgumentType.getString(context, "crate");

        if (!(source.getEntity() instanceof ServerPlayer player)) {
            source.sendFailure(Component.literal("This command can only be used by a player!"));
            return 0;
        }

        var crateBlock = HelsCrates.getCrateBlock(crateId);
        if (crateBlock == null) {
            source.sendFailure(Component.literal("Unknown crate type: " + crateId));
            return 0;
        }

        ItemStack crateStack = new ItemStack(crateBlock.get());
        boolean added = player.getInventory().add(crateStack);
        if (!added) {
            player.drop(crateStack, false);
        }

        source.sendSuccess(() -> Component.literal("Gave you a ")
                .append(crateId)
                .append(" crate"), false);

        return 1;
    }

    // ✅ DROP-IN FIX: reload live server definitions + sync clients
    private static int reload(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();

        CrateDefinitions.reload();
        NetworkingHandler.syncCratesToAll(source.getServer());

        source.sendSuccess(() -> Component.literal("Crate configurations reloaded!"), false);
        return 1;
    }

    // ✅ DROP-IN FIX: list uses live definitions (not baked block definitions)
    private static int list(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();

        source.sendSuccess(() -> Component.literal("=== Available Crates ==="), false);

        for (String crateId : HelsCrates.getAllCrateBlocks().keySet()) {
            String crateName = crateId;

            CrateDefinition def = CrateDefinitions.get(crateId);
            if (def != null) {
                crateName = def.getDisplayName();
            }

            String finalName = crateName;
            source.sendSuccess(() -> Component.literal("  - ")
                    .append(finalName)
                    .append(" (")
                    .append(crateId)
                    .append(")"), false);
        }

        return 1;
    }

    // ✅ DROP-IN FIX: preview uses live definitions (same source as real openings)
    private static int preview(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        String crateId = StringArgumentType.getString(context, "crate");

        if (!(source.getEntity() instanceof ServerPlayer player)) {
            source.sendFailure(Component.literal("This command can only be used by a player!"));
            return 0;
        }

        CrateDefinition definition = CrateDefinitions.get(crateId);
        if (definition == null) {
            source.sendFailure(Component.literal("Unknown crate type: " + crateId));
            return 0;
        }

        player.sendSystemMessage(Component.literal("=== " + definition.getDisplayName() + " Preview ==="));
        player.sendSystemMessage(Component.literal("Rewards (" + definition.getRewards().size() + " possible):"));

        var rewards = definition.getRewards();
        int totalWeight = rewards.stream()
                .filter(r -> !r.isGuaranteed())
                .mapToInt(r -> r.getWeight())
                .sum();

        for (var reward : rewards) {
            String guaranteed = reward.isGuaranteed() ? " [Guaranteed]" : "";
            String chanceText;
            if (reward.isGuaranteed()) {
                chanceText = "100%";
            } else if (totalWeight > 0) {
                double chance = (reward.getWeight() * 100.0) / totalWeight;
                chanceText = String.format("%.1f%%", chance);
            } else {
                chanceText = "N/A";
            }
            player.sendSystemMessage(Component.literal("  - " + reward.getDisplayText() + " (" + chanceText + ")" + guaranteed));
        }

        player.sendSystemMessage(Component.literal("Reward count: " + definition.getMinRewards() + " - " + definition.getMaxRewards()));
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> context) {
        return preview(context);
    }
}
