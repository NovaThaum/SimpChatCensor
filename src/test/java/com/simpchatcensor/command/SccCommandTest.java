package com.simpchatcensor.command;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.stream.IntStream;
import static org.junit.jupiter.api.Assertions.*;

class SccCommandTest {
    @Test
    void administrativeCommandsAndCompletionRequirePermission() {
        var output = new java.util.ArrayList<String>();
        var denied = sender(false, output);
        var command = new SccCommand(null);
        assertTrue(command.onCommand(denied, null, "scc", new String[]{"test", "text"}));
        assertTrue(output.getFirst().contains("没有权限"));
        assertTrue(command.onTabComplete(denied, null, "scc", new String[]{""}).isEmpty());
        var admin = sender(true, output);
        assertEquals(List.of("test"), command.onTabComplete(admin, null, "scc", new String[]{"te"}));
        assertEquals(List.of("add", "remove", "list"), command.onTabComplete(admin, null, "scc", new String[]{"whitelist", ""}));
        command.onCommand(admin, null, "scc", new String[]{"test"});
        assertTrue(output.getLast().contains("test <文本>"));
        command.onCommand(admin, null, "scc", new String[]{"whitelist", "unknown", "value"});
        assertTrue(output.getLast().contains("whitelist <add|remove>"));
    }

    private static org.bukkit.command.CommandSender sender(boolean admin, List<String> output) {
        return (org.bukkit.command.CommandSender) java.lang.reflect.Proxy.newProxyInstance(
                SccCommandTest.class.getClassLoader(), new Class[]{org.bukkit.command.CommandSender.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("hasPermission")) return admin;
                    if (method.getName().equals("sendMessage")) {
                        output.add(net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                                .serialize((net.kyori.adventure.text.Component) args[0]));
                    }
                    return null;
                });
    }

    @Test
    void paginationBoundsOutputAndRejectsInvalidPages() {
        List<String> entries = IntStream.range(0, 25).mapToObj(Integer::toString).toList();
        assertEquals(entries.subList(0, 12), SccCommand.page(entries, 1));
        assertEquals(entries.subList(12, 24), SccCommand.page(entries, 2));
        assertEquals(List.of("24"), SccCommand.page(entries, 3));
        assertEquals(List.of(), SccCommand.page(List.of(), 1));
        for (int page : new int[]{-1, 0, 4, Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> SccCommand.page(entries, page));
        }
    }
}
