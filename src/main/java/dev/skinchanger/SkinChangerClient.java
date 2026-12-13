package dev.skinchanger;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class SkinChangerClient implements ClientModInitializer {
	public static final String MOD_ID = "skinchanger";

	private static KeyMapping openKey;

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(
				Identifier.fromNamespaceAndPath(MOD_ID, "main"));

		openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.skinchanger.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, category));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (openKey.consumeClick()) {
				if (client.screen == null && client.player != null) {
					client.setScreen(new SkinScreen());
				}
			}
		});

		// Reaplica la última skin usada al entrar a un mundo/servidor.
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			if (SkinOverride.currentName() == null) {
				String saved = SkinOverride.loadSavedName();
				if (saved != null) SkinOverride.apply(saved, msg -> {});
			}
		});
	}
}
