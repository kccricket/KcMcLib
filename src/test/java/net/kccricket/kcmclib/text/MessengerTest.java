package net.kccricket.kcmclib.text;

import net.kccricket.kcmclib.text.lang.LocaleMessages;
import net.kccricket.kcmclib.text.lang.Localized;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.Locale;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link Messenger}/{@link Send}: the single entry point that replaced the old split
 * between a plugin-local {@code MessageUtil} and this library's now-deleted {@code
 * CooldownMessenger}. Covers severity styling/prefixing, console routing (ported from the deleted
 * {@code CooldownMessengerTest}), and the throttle modifier.
 */
class MessengerTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private ServerMock server;
    private Messenger messenger;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        LocaleMessages messages = new LocaleMessages(
                Map.of("en_us", cfg("prefix", "[P] ", "greeting", "hello")),
                Map.of(),
                Locale.of("en", "US"));
        LangProvider lang = new LangProvider() {
            @Override
            public Localized lang() {
                return messages.defaultLocale();
            }

            @Override
            public Localized lang(Locale locale) {
                return messages.forLocale(locale);
            }
        };
        messenger = new Messenger(lang);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private static YamlConfiguration cfg(String... kv) {
        YamlConfiguration c = new YamlConfiguration();
        for (int i = 0; i < kv.length; i += 2) {
            c.set(kv[i], kv[i + 1]);
        }
        return c;
    }

    private String plain(PlayerMock player) {
        Component c = player.nextComponentMessage();
        assertNotNull(c, "expected a message but none was sent");
        return PLAIN.serialize(c);
    }

    @Test
    void status_prependsPrefixAndDefaultsWhite() {
        PlayerMock player = server.addPlayer();
        messenger.to(player).status().send("greeting");

        Component sent = player.nextComponentMessage();
        assertEquals("[P] hello", PLAIN.serialize(sent));
        assertEquals(NamedTextColor.WHITE, sent.children().get(1).color());
    }

    @Test
    void error_isRedAndPrefixed() {
        PlayerMock player = server.addPlayer();
        messenger.to(player).error().send("greeting");

        Component sent = player.nextComponentMessage();
        assertEquals("[P] hello", PLAIN.serialize(sent));
        assertEquals(NamedTextColor.RED, sent.children().get(1).color());
    }

    @Test
    void alert_isYellowAndPrefixed() {
        PlayerMock player = server.addPlayer();
        messenger.to(player).alert().send("greeting");

        Component sent = player.nextComponentMessage();
        assertEquals(NamedTextColor.YELLOW, sent.children().get(1).color());
    }

    @Test
    void raw_hasNoPrefixAndOwnsItsColor() {
        PlayerMock player = server.addPlayer();
        messenger.to(player).raw().send(Component.text("styled", NamedTextColor.AQUA));

        Component sent = player.nextComponentMessage();
        assertEquals("styled", PLAIN.serialize(sent));
        assertEquals(NamedTextColor.AQUA, sent.color());
    }

    @Test
    void freshSend_defaultsToRawBehavior() {
        PlayerMock player = server.addPlayer();
        messenger.to(player).send(Component.text("plain"));

        Component sent = player.nextComponentMessage();
        assertEquals("plain", PLAIN.serialize(sent));
        assertNull(sent.color(), "an un-styled Send should not have prefixed or colored the message");
    }

    @Test
    void console_routesToLogNotSendMessage() {
        ConsoleCommandSender console = server.getConsoleSender();
        Logger logger = Logger.getLogger("KcMcLib");
        java.util.List<LogRecord> records = new java.util.ArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                records.add(record);
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        };
        logger.addHandler(handler);
        try {
            messenger.to(console).error().send("greeting");
        } finally {
            logger.removeHandler(handler);
        }

        assertEquals(1, records.size());
        assertEquals(Level.WARNING, records.get(0).getLevel());
        assertEquals("[P] hello", records.get(0).getMessage());
    }

    @Test
    void throttle_suppressesSecondSendWithinWindow() {
        PlayerMock player = server.addPlayer();
        messenger.to(player).status().throttle("cd", 60).send("greeting");
        messenger.to(player).status().throttle("cd", 60).send("greeting");

        assertEquals("[P] hello", plain(player));
        assertNull(player.nextComponentMessage(), "second send within the window must be suppressed");
    }

    @Test
    void throttle_differentKeysTrackedIndependently() {
        PlayerMock player = server.addPlayer();
        messenger.to(player).status().throttle("key1", 60).send("greeting");
        messenger.to(player).status().throttle("key2", 60).send("greeting");

        assertEquals("[P] hello", plain(player));
        assertEquals("[P] hello", plain(player));
    }

    @Test
    void throttle_ignoredForNonPlayerTarget() {
        ConsoleCommandSender console = server.getConsoleSender();
        Logger logger = Logger.getLogger("KcMcLib");
        java.util.List<LogRecord> records = new java.util.ArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                records.add(record);
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        };
        logger.addHandler(handler);
        try {
            messenger.to(console).status().throttle("cd", 60).send("greeting");
            messenger.to(console).status().throttle("cd", 60).send("greeting");
        } finally {
            logger.removeHandler(handler);
        }

        assertEquals(2, records.size(), "console is never throttled");
    }

    @Test
    void forget_clearsThrottleStateForThatPlayer() {
        PlayerMock player = server.addPlayer();
        messenger.to(player).status().throttle("cd", 60).send("greeting");
        messenger.forget(player);
        messenger.to(player).status().throttle("cd", 60).send("greeting");

        assertEquals("[P] hello", plain(player));
        assertEquals("[P] hello", plain(player), "forget() should have reset the cooldown for this player");
    }

    @Test
    void prefixFormattingDoesNotCarryIntoTheMessage() {
        LocaleMessages messages = new LocaleMessages(
                Map.of("en_us", cfg("prefix", "<hover:show_text:tip><bold><gold>[P] ", "greeting", "hello")),
                Map.of(),
                Locale.of("en", "US"));
        LangProvider lang = new LangProvider() {
            @Override
            public Localized lang() {
                return messages.defaultLocale();
            }

            @Override
            public Localized lang(Locale locale) {
                return messages.forLocale(locale);
            }
        };
        PlayerMock player = server.addPlayer();

        new Messenger(lang).to(player).status().send("greeting");

        Component sent = player.nextComponentMessage();
        assertEquals("[P] hello", PLAIN.serialize(sent));
        assertEquals(net.kyori.adventure.text.format.Style.empty(), sent.style(),
                "the parent of the message must carry no style");
        Component message = sent.children().get(1);
        assertEquals("hello", PLAIN.serialize(message));
        assertFalse(message.hasDecoration(net.kyori.adventure.text.format.TextDecoration.BOLD));
        assertNull(message.hoverEvent());
    }
}
