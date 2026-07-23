package net.kccricket.kcmclib.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;

import java.util.ArrayList;
import java.util.List;

/** Pure Adventure {@link Component} helpers with no plugin coupling. */
public final class Components {

    private Components() {
    }

    /**
     * Converts one or more lore {@link Component}s into a lore list suitable for
     * {@link org.bukkit.inventory.meta.ItemMeta#lore(List)}.
     *
     * <p>Each component is split on embedded newline ({@code \n}) boundaries so that
     * multi-line lore strings authored with the {@code <newline>} MiniMessage tag are
     * rendered as separate visual lines by Minecraft. Inherited style (color,
     * decoration, etc.) is carried forward to continuation lines.
     *
     * @param lines one or more lore components to flatten into the result list
     * @return a {@code List<Component>} with one entry per visual lore line
     */
    public static List<Component> toLore(Component... lines) {
        List<Component> result = new ArrayList<>();
        for (Component line : lines) {
            result.addAll(splitLines(line));
        }
        return result;
    }

    /**
     * Splits a single {@link Component} on embedded {@code \n} characters and returns
     * one {@link Component} per resulting line, preserving inherited styles on each
     * segment.
     */
    public static List<Component> splitLines(Component component) {
        List<TextComponent.Builder> builders = new ArrayList<>();
        builders.add(Component.text());
        walk(component, Style.empty(), builders);
        return builders.stream().map(b -> (Component) b.build()).toList();
    }

    private static void walk(Component comp, Style inherited, List<TextComponent.Builder> lines) {
        // Child's explicit style values win; inherited fills any gaps.
        Style merged = comp.style().merge(inherited, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        if (comp instanceof TextComponent text) {
            String[] parts = text.content().split("\n", -1);
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) {
                    lines.add(Component.text());
                }
                if (!parts[i].isEmpty()) {
                    lines.get(lines.size() - 1)
                         .append(Component.text(parts[i]).style(merged));
                }
            }
        } else {
            // Non-text leaf (translatable, keybind, etc.): append without children so
            // the recursion below handles them independently.
            lines.get(lines.size() - 1).append(comp.children(List.of()).style(merged));
        }
        for (Component child : comp.children()) {
            walk(child, merged, lines);
        }
    }
}
