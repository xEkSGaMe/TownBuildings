package ru.example.cloudcore.command;

import com.destroystokyo.paper.event.server.AsyncTabCompleteEvent;
import com.palmergames.bukkit.towny.TownyCommandAddonAPI;
import com.palmergames.bukkit.towny.TownyCommandAddonAPI.CommandType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.server.TabCompleteEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.example.cloudcore.CloudCorePlugin;
import ru.example.cloudcore.institutes.data.MenuType;
import ru.example.cloudcore.institutes.gui.InstituteMenu;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Пользовательские подкоманды Towny: {@code /t <...>}, {@code /town <...>}
 * и {@code /towny <...>} (только институты).
 *
 * <p>Используется официальный {@link TownyCommandAddonAPI}: Towny сам вызывает наш
 * executor и сам добавляет имена подкоманд в tab-completion, поэтому подсказки
 * {@code /t} и {@code /town} продолжают работать и ничего не ломается.</p>
 *
 * <p>Подсказки фильтруются по правам: игрок без нужного permission не увидит
 * подкоманду в списке.</p>
 */
public final class TownySubcommands implements CommandExecutor, TabCompleter, Listener {

    private static final Set<String> TOWN_ROOTS = Set.of("t", "town");
    private static final Set<String> TOWNY_ROOTS = Set.of("towny");

    private final CloudCorePlugin plugin;
    private final Map<String, Binding> bindings = new LinkedHashMap<>();
    private final Set<String> townCommands = new HashSet<>();
    private final Set<String> townyCommands = new HashSet<>();
    private final Set<String> registeredTown = new HashSet<>();
    private final Set<String> registeredTowny = new HashSet<>();

    public TownySubcommands(@NotNull CloudCorePlugin plugin) {
        this.plugin = plugin;

        TCommand tCommand = new TCommand(plugin);

        bindTown("builds", "townbuildings.builds", tCommand::openBuilds);
        bindTown("inventory", "townbuildings.inventory", tCommand::openInventory);
        bindTown("inv", "townbuildings.inventory", tCommand::openInventory);
        bindTown("stock", "townbuildings.stock", tCommand::openStock);
        bindTown("holy", "townbuildings.holy", tCommand::openHoly);
        bindTown("wonders", "townbuildings.wonders", tCommand::openWonders);

        bindInstitute("religion", MenuType.RELIGION);
        bindInstitute("ideology", MenuType.IDEOLOGY);
        bindInstitute("form", MenuType.FORM);
    }

    private void bindTown(@NotNull String name,
                          @NotNull String permission,
                          @NotNull TCommand.Action action) {
        bindings.put(name, new Binding(
                sender -> sender.hasPermission(permission),
                action,
                () -> plugin.getMessagesConfig().get("general.no-permission")));
        townCommands.add(name);
    }

    private void bindInstitute(@NotNull String name, @NotNull MenuType type) {
        bindings.put(name, new Binding(
                this::canUseInstitutes,
                sender -> openInstitute(sender, type),
                () -> plugin.institutesMessages().prefixed("no-permission")));
        townCommands.add(name);
        townyCommands.add(name);
    }

    /** Вызывать на главном потоке, когда Towny уже включён. */
    public void register() {
        for (String name : townCommands) {
            TownyCommandAddonAPI.removeSubCommand(CommandType.TOWN, name);
            if (TownyCommandAddonAPI.addSubCommand(CommandType.TOWN, name, this)) {
                registeredTown.add(name);
            } else {
                plugin.getLogger().warning("[Towny] Не удалось зарегистрировать /t " + name);
            }
        }
        for (String name : townyCommands) {
            TownyCommandAddonAPI.removeSubCommand(CommandType.TOWNY, name);
            if (TownyCommandAddonAPI.addSubCommand(CommandType.TOWNY, name, this)) {
                registeredTowny.add(name);
            } else {
                plugin.getLogger().warning("[Towny] Не удалось зарегистрировать /towny " + name);
            }
        }

        HandlerList.unregisterAll(this);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    public void unregister() {
        for (String name : registeredTown) {
            TownyCommandAddonAPI.removeSubCommand(CommandType.TOWN, name);
        }
        for (String name : registeredTowny) {
            TownyCommandAddonAPI.removeSubCommand(CommandType.TOWNY, name);
        }
        registeredTown.clear();
        registeredTowny.clear();
        HandlerList.unregisterAll(this);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender,
                             @NotNull Command command,
                             @NotNull String label,
                             @NotNull String[] args) {
        Binding binding = bindings.get(command.getName().toLowerCase(Locale.ROOT));
        if (binding == null) return false;

        if (!binding.canUse().test(sender)) {
            sender.sendMessage(binding.denyMessage().get());
            return true;
        }
        return binding.action().run(sender);
    }

    @Override
    public @NotNull List<String> onTabComplete(@NotNull CommandSender sender,
                                               @NotNull Command command,
                                               @NotNull String alias,
                                               @NotNull String[] args) {
        // У наших подкоманд нет аргументов — подсказывать нечего.
        return Collections.emptyList();
    }

    private boolean canUseInstitutes(@NotNull CommandSender sender) {
        return sender.hasPermission(plugin.institutesConfig().permissionNode())
                || sender.hasPermission(plugin.institutesConfig().permissionBypass());
    }

    private boolean openInstitute(@NotNull CommandSender sender, @NotNull MenuType type) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.getMessagesConfig().get("general.player-only"));
            return false;
        }
        if (plugin.institutesService() == null) {
            player.sendMessage(Component.text(
                    "Институты загружаются или БД недоступна. Попробуйте позже.",
                    NamedTextColor.RED));
            return false;
        }
        new InstituteMenu(plugin, type).open(player);
        return true;
    }

    // ---- Скрываем подсказки, если у игрока нет права ----

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTabComplete(@NotNull TabCompleteEvent event) {
        if (!event.isCommand()) return;
        filter(event.getSender(), event.getBuffer(), event.getCompletions(), event::setCompletions);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onAsyncTabComplete(@NotNull AsyncTabCompleteEvent event) {
        if (!event.isCommand()) return;
        filter(event.getSender(), event.getBuffer(), event.getCompletions(), event::setCompletions);
    }

    private void filter(@NotNull CommandSender sender,
                        @Nullable String buffer,
                        @NotNull List<String> completions,
                        @NotNull Consumer<List<String>> setter) {
        if (completions.isEmpty() || !isManagedRoot(buffer)) return;

        List<String> filtered = new ArrayList<>(completions.size());
        boolean changed = false;
        for (String completion : completions) {
            Binding binding = bindings.get(completion.trim().toLowerCase(Locale.ROOT));
            if (binding != null && !binding.canUse().test(sender)) {
                changed = true;
                continue;
            }
            filtered.add(completion);
        }
        if (changed) setter.accept(filtered);
    }

    /** Проверяет, что подсказка запрашивается для первого аргумента /t, /town или /towny. */
    private boolean isManagedRoot(@Nullable String buffer) {
        if (buffer == null) return false;

        String trimmed = buffer.startsWith("/") ? buffer.substring(1) : buffer;
        String[] parts = trimmed.split(" ", -1);

        String root = parts[0].toLowerCase(Locale.ROOT);
        if (!TOWN_ROOTS.contains(root) && !TOWNY_ROOTS.contains(root)) return false;

        // Без пробела подсказываются сами корни (/t, /town, /towny) — их не трогаем.
        // Ровно один пробел означает подсказку первого аргумента (наши подкоманды).
        return parts.length == 2;
    }

    private record Binding(@NotNull Predicate<CommandSender> canUse,
                           @NotNull TCommand.Action action,
                           @NotNull Supplier<Component> denyMessage) {
    }
}
