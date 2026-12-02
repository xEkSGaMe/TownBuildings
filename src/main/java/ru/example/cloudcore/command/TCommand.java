package ru.example.cloudcore.command;

import com.palmergames.bukkit.towny.object.Town;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.example.cloudcore.CloudCorePlugin;
import ru.example.cloudcore.gui.menu.HolySiteMenu;
import ru.example.cloudcore.gui.menu.MainBuildingsMenu;
import ru.example.cloudcore.gui.menu.WonderMenu;

/**
 * Пользовательские действия TownBuildings.
 *
 * <p>Команды регистрируются как подкоманды Towny ({@code /t ...} и {@code /town ...})
 * в {@link TownySubcommands}, чтобы работали штатные подсказки Towny.</p>
 */
public final class TCommand {

    private final CloudCorePlugin plugin;

    public TCommand(@NotNull CloudCorePlugin plugin) {
        this.plugin = plugin;
    }

    public boolean openBuilds(@NotNull CommandSender sender) {
        Player player = playerOnly(sender);
        if (player == null) return false;

        Town town = townOf(player);
        if (town == null) return false;

        if (plugin.menuManager() == null) {
            sender.sendMessage(plugin.getMessagesConfig().get("general.loading"));
            return false;
        }

        MainBuildingsMenu menu = new MainBuildingsMenu(
                plugin, player, town.getUUID(), town.getName());
        plugin.menuManager().register(player, menu);
        menu.open();
        return true;
    }

    public boolean openInventory(@NotNull CommandSender sender) {
        Player player = playerOnly(sender);
        if (player == null) return false;

        Town town = townOf(player);
        if (town == null) return false;

        if (plugin.cityInventoryMenu() == null) {
            sender.sendMessage(plugin.getMessagesConfig().get("general.loading"));
            return false;
        }

        plugin.cityInventoryMenu().openFirstPage(player, town.getUUID(), town.getName());
        return true;
    }

    public boolean openStock(@NotNull CommandSender sender) {
        Player player = playerOnly(sender);
        if (player == null) return false;

        Town town = townOf(player);
        if (town == null) return false;

        if (plugin.cityStockMenu() == null) {
            sender.sendMessage(plugin.getMessagesConfig().get("general.loading"));
            return false;
        }

        plugin.cityStockMenu().openFirstPage(player, town.getUUID(), town.getName());
        return true;
    }

    public boolean openWonders(@NotNull CommandSender sender) {
        Player player = playerOnly(sender);
        if (player == null) return false;

        Town town = townOf(player);
        if (town == null) return false;

        if (!plugin.getConfigManager().features().wonders() || plugin.wonderService() == null) {
            player.sendActionBar(plugin.getMessagesConfig().get("general.internal-error"));
            return false;
        }

        new WonderMenu(plugin, player, town.getUUID(), town.getName(), null).open();
        return true;
    }

    public boolean openHoly(@NotNull CommandSender sender) {
        Player player = playerOnly(sender);
        if (player == null) return false;

        Town town = townOf(player);
        if (town == null) return false;

        if (!plugin.getConfigManager().features().holySites()
                || plugin.holySiteService() == null) {
            player.sendActionBar(plugin.getMessagesConfig().get("general.internal-error"));
            return false;
        }

        new HolySiteMenu(plugin, player, town.getUUID(), town.getName(), null).open();
        return true;
    }

    private @Nullable Player playerOnly(@NotNull CommandSender sender) {
        if (sender instanceof Player player) return player;
        sender.sendMessage(plugin.getMessagesConfig().get("general.player-only"));
        return null;
    }

    private @Nullable Town townOf(@NotNull Player player) {
        if (plugin.towny() == null) {
            player.sendMessage(plugin.getMessagesConfig().get("general.loading"));
            return null;
        }
        Town town = plugin.towny().getTownOf(player);
        if (town == null) {
            player.sendMessage(plugin.getMessagesConfig().get("general.no-town"));
        }
        return town;
    }

    @FunctionalInterface
    public interface Action {
        boolean run(@NotNull CommandSender sender);
    }
}
