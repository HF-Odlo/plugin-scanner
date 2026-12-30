package fr.pluginscanner;

import java.util.Collection;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lit la réponse du serveur à /version <plugin>. Ne dépend pas de Minecraft. */
public final class VersionParser {
	public record PluginVersion(String name, String version) { }

	private static final Pattern LINE = Pattern.compile("^\\s*([\\w.\\-]+) version (\\S.*?)\\s*$");

	private VersionParser() { }

	public static Optional<PluginVersion> parse(String line) {
		Matcher matcher = LINE.matcher(line.replaceAll("§.", ""));
		return matcher.matches()
				? Optional.of(new PluginVersion(matcher.group(1), matcher.group(2)))
				: Optional.empty();
	}

	/** Le serveur peut répondre pour plusieurs plugins (WorldEdit et FastAsyncWorldEdit) : le nom exact gagne. */
	public static Optional<PluginVersion> best(String plugin, Collection<PluginVersion> answers) {
		String wanted = plugin.toLowerCase(Locale.ROOT);
		return answers.stream()
				.filter(answer -> answer.name().equalsIgnoreCase(wanted))
				.findFirst()
				.or(() -> answers.stream()
						.filter(answer -> answer.name().toLowerCase(Locale.ROOT).contains(wanted))
						.findFirst());
	}
}
