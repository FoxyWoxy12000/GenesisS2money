package net.FoxyWoxy.gensiss2money.Core.Blocks;

import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.elements.TextDisplayElement;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class AtmHolder extends ElementHolder {
    public static final Component IDLE = Component.literal("Welcome");

    private final TextDisplayElement screen;

    public AtmHolder(Vec3 offset, float yaw) {
        screen = new TextDisplayElement(IDLE);
        screen.setOffset(offset);
        screen.setYaw(yaw);
        screen.setScale(new Vector3f(0.3f));
        screen.setBackground(0);
        addElement(screen);
    }

    public void show(Component text) {
        screen.setText(text);
    }
}