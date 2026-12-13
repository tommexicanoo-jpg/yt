package dev.skinchanger;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.ClientAsset;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** Descarga la skin de un usuario de Mojang y la sustituye (solo en tu cliente). */
public final class SkinOverride {
	private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
	private static final HttpClient HTTP = HttpClient.newBuilder()
			.followRedirects(HttpClient.Redirect.NORMAL)
			.connectTimeout(Duration.ofSeconds(10))
			.build();

	private record Loaded(String name, Identifier id, ClientAsset.ResourceTexture body, PlayerModelType model) {}
	private record Fetched(String name, byte[] png, boolean slim) {}

	private static volatile Loaded loaded;

	private SkinOverride() {}

	public static String currentName() {
		Loaded l = loaded;
		return l == null ? null : l.name();
	}

	/** Llamado desde el mixin: devuelve la skin modificada o null si no hay override. */
	public static PlayerSkin override(PlayerSkin base) {
		Loaded l = loaded;
		if (l == null) return null;
		return new PlayerSkin(l.body(), base.cape(), base.elytra(), l.model(), base.secure());
	}

	public static void clear() {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			Loaded old = loaded;
			loaded = null;
			if (old != null) mc.getTextureManager().release(old.id());
			saveName(null);
		});
	}

	public static void apply(String rawName, Consumer<Component> status) {
		String name = rawName == null ? "" : rawName.trim();
		if (!NAME.matcher(name).matches()) {
			status.accept(Component.literal("Nombre de usuario no válido."));
			return;
		}
		status.accept(Component.literal("Buscando a " + name + "..."));

		CompletableFuture.supplyAsync(() -> {
			try {
				return fetch(name);
			} catch (Exception e) {
				throw new RuntimeException(e.getMessage(), e);
			}
		}).thenAccept(fetched -> {
			NativeImage image;
			try (var in = new ByteArrayInputStream(fetched.png())) {
				image = NativeImage.read(in);
			} catch (IOException e) {
				status.accept(Component.literal("Error leyendo la imagen: " + e.getMessage()));
				return;
			}
			if (image.getWidth() != 64 || image.getHeight() != 64) {
				image.close();
				status.accept(Component.literal("Skin con formato antiguo (" + image.getWidth() + "x"
						+ image.getHeight() + ") no soportada."));
				return;
			}
			Minecraft mc = Minecraft.getInstance();
			mc.execute(() -> {
				install(mc, fetched, image);
				status.accept(Component.literal("¡Skin de " + fetched.name() + " aplicada!"));
			});
		}).exceptionally(t -> {
			Throwable c = t.getCause() != null ? t.getCause() : t;
			status.accept(Component.literal("Error: " + c.getMessage()));
			return null;
		});
	}

	private static void install(Minecraft mc, Fetched f, NativeImage image) {
		TextureManager tm = mc.getTextureManager();
		Loaded old = loaded;
		if (old != null) tm.release(old.id());

		Identifier id = Identifier.fromNamespaceAndPath(SkinChangerClient.MOD_ID,
				"skin/" + f.name().toLowerCase(Locale.ROOT));
		tm.release(id);
		tm.register(id, new DynamicTexture(() -> "skinchanger:" + f.name(), image));

		// El constructor de 2 argumentos usa la ruta tal cual (sin añadir textures/ ni .png).
		ClientAsset.ResourceTexture body = new ClientAsset.ResourceTexture(id, id);
		loaded = new Loaded(f.name(), id, body, f.slim() ? PlayerModelType.SLIM : PlayerModelType.WIDE);
		saveName(f.name());
	}

	// ---------- Red ----------

	private static Fetched fetch(String name) throws Exception {
		JsonObject profile = JsonParser.parseString(
				getString("https://api.minecraftservices.com/minecraft/profile/lookup/name/" + name,
						"No existe ningún jugador llamado " + name)).getAsJsonObject();
		String uuid = profile.get("id").getAsString();
		String realName = profile.get("name").getAsString();

		JsonObject session = JsonParser.parseString(
				getString("https://sessionserver.mojang.com/session/minecraft/profile/" + uuid,
						"No se pudo obtener el perfil (límite de peticiones, prueba en un minuto).")).getAsJsonObject();

		String texturesB64 = null;
		JsonArray props = session.getAsJsonArray("properties");
		for (JsonElement e : props) {
			JsonObject p = e.getAsJsonObject();
			if ("textures".equals(p.get("name").getAsString())) texturesB64 = p.get("value").getAsString();
		}
		if (texturesB64 == null) throw new IOException("El perfil no tiene texturas.");

		JsonObject textures = JsonParser.parseString(
				new String(Base64.getDecoder().decode(texturesB64), StandardCharsets.UTF_8))
				.getAsJsonObject().getAsJsonObject("textures");
		if (textures == null || !textures.has("SKIN")) throw new IOException("Este jugador usa la skin por defecto.");

		JsonObject skin = textures.getAsJsonObject("SKIN");
		String url = skin.get("url").getAsString().replace("http://", "https://");
		boolean slim = skin.has("metadata")
				&& "slim".equals(skin.getAsJsonObject("metadata").get("model").getAsString());

		HttpResponse<byte[]> res = HTTP.send(
				HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15)).build(),
				HttpResponse.BodyHandlers.ofByteArray());
		if (res.statusCode() != 200) throw new IOException("No se pudo descargar la skin (HTTP " + res.statusCode() + ").");
		return new Fetched(realName, res.body(), slim);
	}

	private static String getString(String url, String notFoundMsg) throws Exception {
		HttpResponse<String> res = HTTP.send(
				HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).build(),
				HttpResponse.BodyHandlers.ofString());
		int code = res.statusCode();
		if (code == 200) return res.body();
		if (code == 204 || code == 404) throw new IOException(notFoundMsg);
		if (code == 429) throw new IOException("Demasiadas peticiones a Mojang, espera un momento.");
		throw new IOException("Mojang respondió HTTP " + code);
	}

	// ---------- Persistencia del último usuario ----------

	private static Path savePath() {
		return FabricLoader.getInstance().getConfigDir().resolve("skinchanger.txt");
	}

	public static String loadSavedName() {
		try {
			Path p = savePath();
			if (!Files.exists(p)) return null;
			String s = Files.readString(p).trim();
			return NAME.matcher(s).matches() ? s : null;
		} catch (IOException e) {
			return null;
		}
	}

	private static void saveName(String name) {
		try {
			Path p = savePath();
			if (name == null) Files.deleteIfExists(p);
			else Files.writeString(p, name);
		} catch (IOException ignored) {}
	}
}
