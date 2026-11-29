package verification.mobpossession;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.fabricmc.api.ClientModInitializer;

public final class ClientInputBridge implements ClientModInitializer {
    private static final Map<String, Integer> KEYS = Map.ofEntries(
        Map.entry("W", 87), Map.entry("A", 65), Map.entry("S", 83), Map.entry("D", 68),
        Map.entry("R", 82), Map.entry("G", 71), Map.entry("SPACE", 32),
        Map.entry("CTRL", 74), Map.entry("SHIFT", 75), Map.entry("MOUSE_LEFT", 85),
        Map.entry("MOUSE_RIGHT", 73)
    );

    @Override
    public void onInitializeClient() {
        var directory = System.getProperty("mobpossession.verificationInput");
        if (directory == null) {
            throw new IllegalStateException("Specify an isolated verifier input directory");
        }
        try {
            var events = Class.forName("net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents");
            var listenerType = Class.forName(events.getName() + "$EndTick");
            var eventType = Class.forName("net.fabricmc.fabric.api.event.Event");
            var input = Path.of(directory);
            var event = events.getField("END_CLIENT_TICK").get(null);
            var listener = Proxy.newProxyInstance(listenerType.getClassLoader(), new Class<?>[] {listenerType},
                (proxy, method, args) -> {
                    if (method.getName().equals("onEndTick")) {
                        runPending(input, args[0]);
                    }
                    return null;
                });
            eventType.getMethod("register", Object.class).invoke(event, listener);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not register isolated GLFW verifier", exception);
        }
    }

    private static void runPending(Path directory, Object minecraft) throws Exception {
        var pending = directory.resolve("request");
        if (!Files.exists(pending)) return;
        var components = Files.readString(pending).trim().split(" ");
        Files.delete(pending);
        var id = components[0];
        String response;
        try {
            if (components[1].equals("probe")) {
                response = id + " OK " + inspectTarget(minecraft);
            } else {
                int action = components[1].equals("down") ? 1 : 0;
                if (System.getProperty("mobpossession.verificationKeyboard").equals("sdl")) {
                    emitSdlKey(components[2], action);
                } else {
                    emitGlfwKey(KEYS.get(components[2]), action);
                }
                response = id + " OK";
            }
        } catch (Exception exception) {
            response = id + " ERROR " + exception;
        }
        Files.writeString(directory.resolve("response"), response);
    }

    private static String inspectTarget(Object minecraft) throws Exception {
        var mod = Class.forName("dev.mobpossession.client.MobPossessionClient");
        var method = mod.getDeclaredMethod("findLookedAtMob", minecraft.getClass());
        method.setAccessible(true);
        var target = method.invoke(null, minecraft);
        if (target != null) return "TARGET";
        return "NO_TARGET player=" + readField(minecraft, "player", "field_1724")
            + " crosshair=" + readField(minecraft, "hitResult", "field_1765");
    }

    private static Object readField(Object instance, String... names) throws IllegalAccessException {
        for (String name : names) {
            try {
                var field = instance.getClass().getDeclaredField(name);
                field.setAccessible(true);
                return field.get(instance);
            } catch (NoSuchFieldException ignored) {
                // Named Mojang and intermediary clients expose different field names.
            }
        }
        return "unavailable";
    }

    private static void emitGlfwKey(int key, int action) throws Exception {
        var glfw = Class.forName("org.lwjgl.glfw.GLFW");
        var callbackType = Class.forName("org.lwjgl.glfw.GLFWKeyCallbackI");
        long window = (long) glfw.getMethod("glfwGetCurrentContext").invoke(null);
        if (window == 0) throw new IllegalStateException("The active Minecraft GLFW window has no context");
        Method set = glfw.getMethod("glfwSetKeyCallback", long.class, callbackType);
        Object original = set.invoke(null, window, null);
        if (original == null) throw new IllegalStateException("The Minecraft GLFW window has no keyboard callback");
        set.invoke(null, window, original);
        int scanCode = (int) glfw.getMethod("glfwGetKeyScancode", int.class).invoke(null, key);
        callbackType.getMethod("invoke", long.class, int.class, int.class, int.class, int.class)
            .invoke(original, window, key, scanCode, action, 0);
    }

    private static void emitSdlKey(String key, int action) throws Exception {
        String binding = switch (key) {
            case "CTRL" -> "J";
            case "SHIFT" -> "K";
            case "MOUSE_LEFT" -> "U";
            case "MOUSE_RIGHT" -> "I";
            default -> key;
        };
        var minecraftType = Class.forName("net.minecraft.client.Minecraft");
        var game = minecraftType.getMethod("getInstance").invoke(null);
        var window = minecraftType.getMethod("getWindow").invoke(game);
        long handle = (long) window.getClass().getMethod("handle").invoke(window);
        var keyboard = minecraftType.getField("keyboardHandler").get(game);
        var eventType = Class.forName("net.minecraft.client.input.KeyEvent");
        var constants = Class.forName("com.mojang.blaze3d.platform.InputConstants");
        int scanCode = constants.getField("KEY_" + binding).getInt(null);
        int keyCode = binding.length() == 1 ? Character.toLowerCase(binding.charAt(0)) : 32;
        var event = eventType.getConstructor(int.class, int.class, int.class).newInstance(scanCode, keyCode, 0);
        keyboard.getClass().getMethod("keyPress", long.class, int.class, eventType)
            .invoke(keyboard, handle, action, event);
    }
}
