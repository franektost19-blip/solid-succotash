package pl.autosell;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class AutoSellMod implements ClientModInitializer {
    static KeyBinding open;

    @Override
    public void onInitializeClient() {
        Config.load();
        open = KeyBindingHelper.registerKeyBinding(
            new KeyBinding("key.autosell.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "AutoSell"));
        ClientTickEvents.END_CLIENT_TICK.register(c -> {
            while (open.wasPressed()) c.setScreen(new AutoSellScreen());
            Bot.tick(c);
        });
        ClientReceiveMessageEvents.GAME.register((m, overlay) -> { if (!overlay) Bot.onChat(m.getString()); });
        HudRenderCallback.EVENT.register(Bot::renderHud);
    }
}
