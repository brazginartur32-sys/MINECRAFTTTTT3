package com.mavmavcat.domkredit.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.util.FormattedCharSequence;

/** Человек с настоящими руками: чем занят, во что одет, что говорит. */
@Environment(EnvType.CLIENT)
public class PersonState extends ArmedEntityRenderState {
    public int act;
    public int skin;
    /** Насколько лежит (0…1) и как: −1 — лицом вниз, 1 — на спине. */
    public float lay;
    public int side;
    public boolean cuffed;
    /** Сидит в машине. */
    public boolean seated;
    /** Длинная мантия или халат вместо куртки. */
    public boolean robe;
    /** У каждого свой такт: толпа не движется как один. */
    public float phase;
    public java.util.List<FormattedCharSequence> speech = java.util.List.of();
}
