package fr.pluginscanner.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;

import fr.pluginscanner.PluginDetector.DetectedPlugin;
import fr.pluginscanner.VersionParser;
import fr.pluginscanner.VersionParser.PluginVersion;

/** Envoie /version <plugin> pour chaque plugin, un à la fois, et affiche un résumé à la fin. */
final class VersionQuery {
	/** 30 ticks (1,5 s) entre deux commandes, pour ne pas être expulsé pour spam. */
	private static final int MIN_TICKS = 30;
	/** Sans réponse au bout de 3 s, on passe au suivant. */
	private static final int MAX_TICKS = 60;
	private static final List<String> VERSION_COMMANDS = List.of("bukkit:version", "version", "ver", "about");

	private static final ArrayDeque<String> queue = new ArrayDeque<>();
	private static final List<PluginVersion> answers = new ArrayList<>();
	private static final List<String> results = new ArrayList<>();

	private static FabricClientCommandSource source;
	private static ClientPacketListener connection;
	private static String command;
	private static String current;
	private static int ticks;

	private VersionQuery() { }

	static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(VersionQuery::tick);
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (current == null || overlay) return;

			for (String line : message.getString().split("\n")) {
				VersionParser.parse(line).ifPresent(answers::add);
			}
		});
	}

	static boolean isRunning() {
		return source != null;
	}

	static void start(FabricClientCommandSource newSource, ClientPacketListener newConnection,
			Set<String> serverCommands, List<DetectedPlugin> plugins) {
		Optional<String> available = VERSION_COMMANDS.stream().filter(serverCommands::contains).findFirst();

		if (available.isEmpty()) {
			newSource.sendFeedback(Component.literal("Versions indisponibles : ce serveur n'autorise pas /version.")
					.withStyle(ChatFormatting.GRAY));
			return;
		}

		source = newSource;
		connection = newConnection;
		command = available.get();
		plugins.forEach(plugin -> queue.add(plugin.name()));
		source.sendFeedback(Component.literal("Recherche des versions (environ "
				+ (int) Math.ceil(plugins.size() * MIN_TICKS / 20.0) + " s ou plus)...").withStyle(ChatFormatting.GRAY));
		next();
	}

	private static void tick(Minecraft client) {
		if (source == null) return;

		// Déconnexion ou changement de serveur : on abandonne.
		if (client.getConnection() != connection) {
			reset();
			return;
		}

		ticks++;

		if (ticks < MIN_TICKS || (answers.isEmpty() && ticks < MAX_TICKS)) return;

		results.add(current + " : " + VersionParser.best(current, answers)
				.map(PluginVersion::version)
				.orElse("inconnue"));

		if (queue.isEmpty()) {
			finish();
		} else {
			next();
		}
	}

	private static void next() {
		current = queue.poll();
		answers.clear();
		ticks = 0;
		connection.sendCommand(command + " " + current);
	}

	private static void finish() {
		source.sendFeedback(Component.literal("Versions des plugins").withStyle(ChatFormatting.GOLD));

		for (String result : results) {
			source.sendFeedback(Component.literal(" • " + result));
		}

		String list = String.join(", ", results);
		source.sendFeedback(Component.literal("[Copier les versions]").withStyle(style -> style
				.withColor(ChatFormatting.AQUA)
				.withClickEvent(new ClickEvent.CopyToClipboard(list))));
		reset();
	}

	private static void reset() {
		queue.clear();
		answers.clear();
		results.clear();
		source = null;
		connection = null;
		current = null;
	}
}
