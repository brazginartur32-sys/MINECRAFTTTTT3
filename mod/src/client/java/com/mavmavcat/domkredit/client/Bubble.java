package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.entity.ModNpc;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

/** Реплика над именем: до четырёх коротких строк, видна вблизи. */
@Environment(EnvType.CLIENT)
final class Bubble {
    private Bubble() {
    }

    static List<FormattedCharSequence> of(Font font, ModNpc e, double distance) {
        String text = distance < 28.0 * 28.0 ? e.speech() : "";
        return text.isEmpty() ? List.of() : font.split(FormattedText.of(text), 118);
    }

    /** y — над чем повиснет. */
    static void submit(Font font, List<FormattedCharSequence> speech, double y, int light, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        if (speech.isEmpty()) {
            return;
        }

        int n = Math.min(4, speech.size());
        pose.pushPose();
        pose.translate(0.0, y, 0.0);
        pose.mulPose(camera.orientation);
        pose.scale(0.0225F, -0.0225F, 0.0225F);
        for (int i = 0; i < n; i++) {
            FormattedCharSequence line = speech.get(i);
            float w = font.width(line);
            out.submitText(pose, -w / 2.0F, (i - n) * 10.0F, line, false, Font.DisplayMode.NORMAL, light, 0xFFFFF3C4, 0xB0101418, 0);
        }

        pose.popPose();
    }
}
