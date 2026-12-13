package dev.skinchanger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class SkinScreen extends Screen {
	private EditBox nameBox;
	private StringWidget status;

	public SkinScreen() {
		super(Component.literal("Skin Changer"));
	}

	@Override
	protected void init() {
		int cx = this.width / 2;
		int cy = this.height / 2;

		Component title = Component.literal("Skin de qué usuario quieres usar:");
		int tw = this.font.width(title);
		this.addRenderableWidget(new StringWidget(cx - tw / 2, cy - 52, tw, 12, title, this.font));

		this.nameBox = new EditBox(this.font, cx - 100, cy - 32, 200, 20, Component.literal("Usuario"));
		this.nameBox.setMaxLength(16);
		this.nameBox.setHint(Component.literal("Nombre de usuario"));
		String current = SkinOverride.currentName();
		if (current != null) this.nameBox.setValue(current);
		this.addRenderableWidget(this.nameBox);
		this.setInitialFocus(this.nameBox);

		this.addRenderableWidget(Button.builder(Component.literal("Aplicar"), b -> applyNow())
				.bounds(cx - 100, cy, 98, 20).build());
		this.addRenderableWidget(Button.builder(Component.literal("Quitar skin"), b -> {
			SkinOverride.clear();
			setStatus("Skin restablecida a la tuya.");
		}).bounds(cx + 2, cy, 98, 20).build());
		this.addRenderableWidget(Button.builder(Component.literal("Cerrar"), b -> this.onClose())
				.bounds(cx - 100, cy + 26, 200, 20).build());

		this.status = new StringWidget(cx - 100, cy + 56, 200, 12, Component.empty(), this.font);
		this.addRenderableWidget(this.status);
	}

	private void applyNow() {
		SkinOverride.apply(this.nameBox.getValue(), this::setStatus);
	}

	/** Seguro para llamarse desde cualquier hilo. */
	private void setStatus(Component msg) {
		Minecraft.getInstance().execute(() -> {
			if (this.status != null) this.status.setMessage(msg);
		});
	}

	private void setStatus(String msg) {
		setStatus(Component.literal(msg));
	}
}
