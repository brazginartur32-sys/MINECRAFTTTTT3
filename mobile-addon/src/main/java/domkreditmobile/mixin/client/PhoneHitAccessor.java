package domkreditmobile.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Доступ к приватной записи PhoneScreen.Hit (кнопка на экране телефона). */
@Mixin(targets = "com.mavmavcat.domkredit.client.PhoneScreen$Hit", remap = false)
public interface PhoneHitAccessor {
    @Accessor("x")
    int domkreditmobile$x();

    @Accessor("y")
    int domkreditmobile$y();

    @Accessor("w")
    int domkreditmobile$w();

    @Accessor("h")
    int domkreditmobile$h();

    @Accessor("clipTop")
    int domkreditmobile$clipTop();

    @Accessor("clipBottom")
    int domkreditmobile$clipBottom();

    @Accessor("action")
    Runnable domkreditmobile$action();
}
