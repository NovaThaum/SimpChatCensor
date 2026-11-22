package com.simpchatcensor.command;

import com.simpchatcensor.SimpChatCensorPlugin;
import com.simpchatcensor.detection.GeoIpDatabaseUpdater;
import com.simpchatcensor.util.ColorUtil;
import com.simpchatcensor.util.SchedulerUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class SccCommand implements CommandExecutor, TabCompleter {
    private final SimpChatCensorPlugin plugin;
    private final AtomicBoolean geoIpUpdateRunning = new AtomicBoolean();

    public SccCommand(SimpChatCensorPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("simpchatcensor.admin")) {
            send(sender, "&c你没有权限使用这个命令。");
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender, label);
            return true;
        }

        String subCommand = args[0].toLowerCase(Locale.ROOT);
        switch (subCommand) {
            case "reload" -> {
                plugin.reloadPlugin();
                send(sender, "&aSimpChatCensor 配置已重载。");
                return true;
            }
            case "add" -> {
                String word = joinTail(args, 1);
                if (word.isBlank()) {
                    send(sender, "&c用法: /" + label + " add <词/正则>");
                    return true;
                }
                if (plugin.configManager().addBannedWord(word)) {
                    plugin.reloadPlugin();
                    send(sender, "&a已添加: &f" + word);
                } else {
                    send(sender, "&e该条目已存在或为空。");
                }
                return true;
            }
            case "remove" -> {
                String word = joinTail(args, 1);
                if (word.isBlank()) {
                    send(sender, "&c用法: /" + label + " remove <词/正则>");
                    return true;
                }
                if (plugin.configManager().removeBannedWord(word)) {
                    plugin.reloadPlugin();
                    send(sender, "&a已删除: &f" + word);
                } else {
                    send(sender, "&e没有找到该条目。");
                }
                return true;
            }
            case "list" -> {
                sendPage(sender, plugin.bannedWordManager().bannedWords(), args, 1, "违禁词", "/" + label + " list");
                return true;
            }
            case "test" -> {
                String text = joinTail(args, 1);
                if (text.isBlank()) {
                    send(sender, "&c用法: /" + label + " test <文本>");
                    return true;
                }
                var result = plugin.bannedWordManager().scan(text);
                send(sender, "&7高级规范化: &f" + com.simpchatcensor.detection.TextPreprocessor.advanced(text));
                if (result.isEmpty()) {
                    send(sender, "&a未命中内容规则（不测试刷屏历史或 bypass）。");
                } else {
                    var match = result.orElseThrow();
                    send(sender, "&e检测类型: &f" + match.type().key() + " &e动作: &f" + match.action());
                    send(sender, "&e原文命中: &f" + match.detectedText() + " &e规则: &f" + match.rule());
                    send(sender, "&e说明: &f" + match.detail());
                    if (match.action() == com.simpchatcensor.config.DetectionAction.FILTER) {
                        send(sender, "&7过滤预览: &f" + plugin.bannedWordManager().censor(text, match));
                    }
                }
                return true;
            }
            case "geoip" -> {
                return handleGeoIp(sender, label, args);
            }
            case "whitelist" -> {
                return handleWhitelist(sender, label, args);
            }
            default -> {
                sendHelp(sender, label);
                return true;
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("simpchatcensor.admin")) {
            return List.of();
        }

        if (args.length == 1) {
            return filter(List.of("reload", "add", "remove", "list", "test", "geoip", "whitelist"), args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("geoip")) {
            return filter(List.of("reload", "update"), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("whitelist")) {
            return filter(List.of("add", "remove", "list"), args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("whitelist") && args[1].equalsIgnoreCase("remove")) {
            return filter(plugin.configManager().whitelistEntries(), args[2]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("remove")) {
            return filter(plugin.bannedWordManager().bannedWords(), args[1]);
        }
        return List.of();
    }

    private boolean handleGeoIp(CommandSender sender, String label, String[] args) {
        if (args.length < 2 || (!args[1].equalsIgnoreCase("reload") && !args[1].equalsIgnoreCase("update"))) {
            send(sender, "&c用法: /" + label + " geoip <reload|update>");
            return true;
        }

        if (args[1].equalsIgnoreCase("update")) {
            return updateGeoIp(sender);
        }

        plugin.reloadPlugin();
        send(sender, "&aGeoIP 数据库已重新加载。");
        return true;
    }

    private boolean updateGeoIp(CommandSender sender) {
        if (!geoIpUpdateRunning.compareAndSet(false, true)) {
            send(sender, "&eGeoIP 数据库正在更新，请稍后再试。");
            return true;
        }

        send(sender, "&e正在下载 GeoIP 数据库，完成后会自动重载。");
        var snapshot = plugin.configManager().getConfig();
        CompletableFuture
                .supplyAsync(() -> {
                    try {
                        return GeoIpDatabaseUpdater.download(snapshot);
                    } catch (Exception exception) {
                        throw new GeoIpUpdateException(exception);
                    }
                })
                .whenComplete((result, throwable) -> {
                    geoIpUpdateRunning.set(false);
                    if (!plugin.isEnabled()) return;
                    SchedulerUtil.runGlobal(plugin, () -> {
                        if (!plugin.isEnabled()) return;
                        if (throwable != null) {
                            Throwable cause = unwrapGeoIpUpdateError(throwable);
                            send(sender, "&cGeoIP 数据库更新失败: &f" + cause.getMessage());
                            return;
                        }

                        plugin.reloadPlugin();
                        send(sender, "&aGeoIP 数据库已更新并重新加载: &f"
                                + result.database().getFileName()
                                + " &7("
                                + formatBytes(result.bytes())
                                + ")");
                    });
                });
        return true;
    }

    private boolean handleWhitelist(CommandSender sender, String label, String[] args) {
        if (args.length >= 2 && args[1].equalsIgnoreCase("list")) {
            sendPage(sender, plugin.configManager().whitelistEntries(), args, 2, "白名单", "/" + label + " whitelist list");
            return true;
        }
        if (args.length != 3 || (!args[1].equalsIgnoreCase("add") && !args[1].equalsIgnoreCase("remove"))) {
            send(sender, "&c用法: /" + label + " whitelist <add|remove> <IP/域名> 或 whitelist list [页码]");
            return true;
        }
        boolean remove = args[1].equalsIgnoreCase("remove");
        boolean changed = remove ? plugin.configManager().removeWhitelistEntry(args[2])
                : plugin.configManager().addWhitelistEntry(args[2]);
        if (changed) {
            plugin.reloadPlugin();
            send(sender, remove ? "&a已移出白名单: &f" + args[2] : "&a已加入白名单: &f" + args[2]);
        } else {
            send(sender, "&e未修改白名单，请检查条目是否存在、格式和控制台保存错误。");
        }
        return true;
    }

    private void sendPage(CommandSender sender, List<String> values, String[] args, int pageIndex,
                          String title, String usage) {
        int pages = Math.max(1, (values.size() + 11) / 12);
        int page;
        try {
            if (args.length > pageIndex + 1) throw new IllegalArgumentException();
            page = args.length == pageIndex ? 1 : Integer.parseInt(args[pageIndex]);
            List<String> entries = page(values, page);
            send(sender, "&a" + title + "数量: &f" + values.size() + " &7第 " + page + "/" + pages + " 页");
            for (String entry : entries) send(sender, "&7- &f" + entry);
            if (page < pages) send(sender, "&7下一页: " + usage + " " + (page + 1));
        } catch (IllegalArgumentException exception) {
            send(sender, "&c用法: " + usage + " [页码]，页码范围 1 到 " + pages);
        }
    }

    static List<String> page(List<String> values, int page) {
        int pages = Math.max(1, (values.size() + 11) / 12);
        if (page < 1 || page > pages) throw new IllegalArgumentException("page out of range");
        int start = (page - 1) * 12;
        return List.copyOf(values.subList(start, Math.min(start + 12, values.size())));
    }

    private void sendHelp(CommandSender sender, String label) {
        send(sender, "&eSimpChatCensor 命令:");
        send(sender, "&7/" + label + " reload &f- 重载配置");
        send(sender, "&7/" + label + " add <词/正则> &f- 添加消息黑名单条目");
        send(sender, "&7/" + label + " remove <词> &f- 删除违禁词");
        send(sender, "&7/" + label + " list [页码] &f- 分页显示词库");
        send(sender, "&7/" + label + " test <文本> &f- 只测试内容规则，不执行处罚");
        send(sender, "&7/" + label + " geoip reload &f- 重载 GeoIP 数据库");
        send(sender, "&7/" + label + " geoip update &f- 下载并重载 GeoIP 数据库");
        send(sender, "&7/" + label + " whitelist <add|remove> <IP/域名> &f- 管理白名单");
        send(sender, "&7/" + label + " whitelist list [页码] &f- 查看白名单");
        send(sender, "&7详细说明: &fplugins/SimpChatCensor/USAGE.md");
    }

    private void send(CommandSender sender, String message) {
        var component = ColorUtil.component(message, Map.of());
        if (sender instanceof org.bukkit.entity.Player player) {
            SchedulerUtil.runForPlayer(plugin, player, () -> {
                if (player.isOnline()) player.sendMessage(component);
            });
        } else {
            sender.sendMessage(component);
        }
    }

    private static String joinTail(String[] args, int start) {
        if (start >= args.length) {
            return "";
        }
        return String.join(" ", Arrays.copyOfRange(args, start, args.length)).trim();
    }

    private static List<String> filter(List<String> values, String token) {
        String normalized = token.toLowerCase(Locale.ROOT);
        List<String> output = new ArrayList<>();
        for (String value : values) {
            if (value.toLowerCase(Locale.ROOT).startsWith(normalized)) {
                output.add(value);
            }
        }
        return output;
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024L * 1024L) {
            return bytes / 1024L + " KiB";
        }
        return "%.1f MiB".formatted(bytes / 1024.0 / 1024.0);
    }

    private static Throwable unwrapGeoIpUpdateError(Throwable throwable) {
        Throwable current = throwable;
        while ((current instanceof CompletionException || current instanceof GeoIpUpdateException)
                && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private static final class GeoIpUpdateException extends RuntimeException {
        private GeoIpUpdateException(Throwable cause) {
            super(cause);
        }
    }
}
