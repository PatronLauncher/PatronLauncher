package com.patron.pclient.lf.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import com.patron.pclient.lf.Text189;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * PClient rozeti: metindeki özel karakter ({@link Text189#BADGE}) yerine logo çizilir. 1.16 öncesinde metin
 * stili yazı tipi taşımadığı için diğer sürümlerdeki "pclient:badge" yazı tipinin karşılığı budur.
 */
@Mixin(TextRenderer.class)
public abstract class TextRendererMixin {
	@Unique private static final float PCLIENT$ADVANCE = 9f;

	@Shadow private float x;
	@Shadow private float y;
	@Shadow private float red;
	@Shadow private float green;
	@Shadow private float blue;
	@Shadow private float alpha;

	/** Gölge geçişinde logo çizilmez (yalnızca yer kaplar). */
	@Unique private boolean pclient$shadowPass;

	@Inject(method = "drawLayer(Ljava/lang/String;FFIZ)I", at = @At("HEAD"))
	private void pclient$pass(String text, float x, float y, int color, boolean shadow, CallbackInfoReturnable<Integer> cir) {
		pclient$shadowPass = shadow;
	}

	@Inject(method = "drawLayer(CZ)F", at = @At("HEAD"), cancellable = true)
	private void pclient$badge(char c, boolean italic, CallbackInfoReturnable<Float> cir) {
		if (c != Text189.BADGE) return;
		if (!pclient$shadowPass) {
			MinecraftClient.getInstance().getTextureManager().bindTexture(com.patron.pclient.lf.Textures189.bundledId("textures/font/badge.png"));
			GlStateManager.color(1f, 1f, 1f, alpha);
			float x0 = x, y0 = y - 0.5f;
			GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
			GL11.glTexCoord2f(0f, 0f);
			GL11.glVertex3f(x0, y0, 0f);
			GL11.glTexCoord2f(0f, 1f);
			GL11.glVertex3f(x0, y0 + 8f, 0f);
			GL11.glTexCoord2f(1f, 0f);
			GL11.glVertex3f(x0 + 8f, y0, 0f);
			GL11.glTexCoord2f(1f, 1f);
			GL11.glVertex3f(x0 + 8f, y0 + 8f, 0f);
			GL11.glEnd();
			GlStateManager.color(red, green, blue, alpha);
		}
		cir.setReturnValue(PCLIENT$ADVANCE);
	}

	@Inject(method = "getCharWidth", at = @At("HEAD"), cancellable = true)
	private void pclient$badgeWidth(char c, CallbackInfoReturnable<Integer> cir) {
		if (c == Text189.BADGE) cir.setReturnValue((int) PCLIENT$ADVANCE);
	}
}
