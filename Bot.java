package pl.autosell;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.*;

public final class Bot {
    public static boolean running;
    public static String status = "Zatrzymano";
    static long startMs, nextSell, nextTrash, nextDrop;
    static BlockPos farmCenter;
    static int activeMode = -1;
    static int trashTicks = -1;
    static final boolean[] down = new boolean[4];

    /** Cykl: 0 brak, 1 sprzedaż */
    static int phase, phaseTicks;
    static long session;

    static final Set<Item> JUNK = Set.of(Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.STONE, Items.DEEPSLATE,
        Items.DIRT, Items.GRAVEL, Items.ANDESITE, Items.DIORITE, Items.GRANITE, Items.TUFF, Items.NETHERRACK, Items.CALCITE);
    static final Map<String, List<Block>> ORES = Map.of(
        "iron", List.of(Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE),
        "copper", List.of(Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE),
        "coal", List.of(Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE),
        "diamond", List.of(Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE),
        "redstone", List.of(Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE),
        "lapis", List.of(Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE),
        "quartz", List.of(Blocks.NETHER_QUARTZ_ORE));

    public static void start() {
        long now = System.currentTimeMillis();
        running = true; startMs = now;
        nextSell = now + Config.I.sellMinutes * 60_000L;
        nextTrash = now + 20 * 60_000L; nextDrop = now + 5_000L;
        status = "Działa";
        phase = 0; session = 0;
        activeMode = -1; farmCenter = null;
    }

    /** Adres aktualnego serwera (do podpisu w GUI). */
    public static String server() {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.isInSingleplayer()) return "Gra jednoosobowa";
        var e = c.getCurrentServerEntry();
        return e == null || e.address == null || e.address.isBlank() ? "Brak serwera" : e.address;
    }

    static boolean command(String cmd) {
        ClientPlayerEntity p = MinecraftClient.getInstance().player;
        if (p == null || cmd == null || cmd.isBlank()) return false;
        p.networkHandler.sendChatCommand(cmd);
        return true;
    }

    public static void stop() {
        running = false; status = "Zatrzymano";
        phase = 0; trashTicks = -1;
        pause();
    }

    public static void trashNow() {
        ClientPlayerEntity p = MinecraftClient.getInstance().player;
        if (p == null) return;
        p.networkHandler.sendChatCommand("kosz");
        trashTicks = 0;
    }

    static void toggleMod(int i) { Config.I.mods[i] = !Config.I.mods[i]; Config.save(); }

    public static void tick(MinecraftClient c) {
        ClientPlayerEntity p = c.player;
        if (p == null || c.world == null || c.interactionManager == null) { if (running) stop(); return; }
        Config f = Config.I;

        // obsługa okna /kosz (działa też bez Start, dla przycisku "Wrzuć teraz")
        if (trashTicks >= 0) {
            trashTicks++;
            pause();
            if (c.currentScreen instanceof GenericContainerScreen s) {
                if (moveJunk(c, p, s) || trashTicks > 60) { p.closeHandledScreen(); trashTicks = -1; }
            } else if (trashTicks > 40) trashTicks = -1;
            return;
        }
        if (!running) return;

        long now = System.currentTimeMillis();
        if (c.currentScreen != null && !(c.currentScreen instanceof AutoSellScreen)
                && isCaptcha(c.currentScreen.getTitle().getString())) { captchaStop(); return; }
        if (c.currentScreen == null) {
            for (int i = 0; i < 4; i++) {
                int k = f.binds[i];
                if (k <= 0) continue;
                boolean d = net.minecraft.client.util.InputUtil.isKeyPressed(c.getWindow().getHandle(), k);
                if (d && !down[i]) toggleMod(i);
                down[i] = d;
            }
        }

        if (f.mods[3] && p.getHealth() <= 3f) {
            stop();
            p.networkHandler.getConnection().disconnect(Text.literal("[AutoSell] Auto-wylog: niskie HP"));
            return;
        }

        if (phase > 0) { pause(); cycle(c, p, f); return; }
        if (f.mods[1] && now >= nextTrash) { nextTrash = now + 20 * 60_000L; trashNow(); return; }
        if (now >= nextSell && c.currentScreen == null) {
            nextSell = now + f.sellMinutes * 60_000L; phase = 1; phaseTicks = 0; return;
        }
        if (f.mods[2] && now >= nextDrop) { nextDrop = now + 5_000L; dropJunk(c, p); }
        if (f.mods[0] && eat(c, p)) return;
        if (p.isUsingItem()) { pause(); return; }
        mine(c);
    }

    static void next(int ph) { phase = ph; phaseTicks = 0; }

    static void cycle(MinecraftClient c, ClientPlayerEntity p, Config f) {
        int t = phaseTicks++;
        if (phase != 1) { next(0); return; }
        if (t == 0) { status = "Sprzedaję"; if (!command(f.sellCommand)) next(0); return; }
        if (t == 20 && c.currentScreen instanceof GenericContainerScreen s) clickSell(c, p, s, f.sellButton);
        if (t >= 60) {
            if (c.currentScreen instanceof GenericContainerScreen) p.closeHandledScreen();
            status = "Działa";
            next(0);
        }
    }

    /** Klika tylko przedmiot o pasującej nazwie, żeby niczego przypadkiem nie kupić. */
    static void clickSell(MinecraftClient c, ClientPlayerEntity p, GenericContainerScreen s, String name) {
        if (name == null || name.isBlank()) return;
        for (Slot sl : s.getScreenHandler().slots) {
            if (sl.inventory != p.getInventory() && sl.hasStack()
                    && sl.getStack().getName().getString().toLowerCase().contains(name.toLowerCase())) {
                c.interactionManager.clickSlot(s.getScreenHandler().syncId, sl.id, 0, SlotActionType.PICKUP, p);
                return;
            }
        }
        status = "Brak przycisku sprzedaży";
    }

    static boolean pathing;
    static long nextMine;
    static List<String> minedOres = List.of();

    static IBaritone baritone() { return BaritoneAPI.getProvider().getPrimaryBaritone(); }

    /** Zatrzymuje Baritone (sprzedaż, jedzenie, kosz, stop). */
    static void pause() {
        if (!pathing) return;
        baritone().getPathingBehavior().cancelEverything();
        pathing = false; nextMine = 0;
    }

    /** Baritone sam szuka wybranych rud (tryb 0) albo zbiera brodawki (tryb 1). */
    static void mine(MinecraftClient c) {
        if (Config.I.mode == 1) { farmWart(c); return; }
        if (activeMode != 0) { pause(); activeMode = 0; nextMine = 0; minedOres = List.of(); }
        if (!Config.I.ores.equals(minedOres)) { pause(); nextMine = 0; }
        Block[] blocks = Config.I.ores.stream().flatMap(id -> ORES.getOrDefault(id, List.of()).stream()).toArray(Block[]::new);
        if (blocks.length == 0) { pause(); status = "Nie wybrano rud"; return; }
        if (pathing && baritone().getMineProcess().isActive()) { status = "Kopanie rud"; return; }
        long now = System.currentTimeMillis();
        if (now < nextMine) { status = "Szukam rud"; return; }
        nextMine = now + 5_000L;
        minedOres = List.copyOf(Config.I.ores);
        baritone().getMineProcess().mine(blocks);
        pathing = true;
    }

    /** Zbiera dojrzałe brodawki i od razu sadzi je z powrotem na piasku dusz (replant robi Baritone). */
    static void farmWart(MinecraftClient c) {
        if (activeMode != 1) {
            pause(); activeMode = 1; nextMine = 0;
            farmCenter = c.player.getBlockPos();
        }
        var st = BaritoneAPI.getSettings();
        st.replantNetherWart.value = true;
        st.replantCrops.value = true;
        if (pathing && baritone().getFarmProcess().isActive()) { status = "Zbieram brodawki"; return; }
        long now = System.currentTimeMillis();
        if (now < nextMine) { status = "Czekam, aż brodawki dorosną"; return; }
        nextMine = now + 15_000L;
        baritone().getFarmProcess().farm(Config.I.wartRange, farmCenter);
        pathing = true;
    }

    /** @return true gdy bot właśnie je (wstrzymuje kopanie) */
    static boolean eat(MinecraftClient c, ClientPlayerEntity p) {
        if (p.getHungerManager().getFoodLevel() > 6) return false;
        if (p.isUsingItem()) { pause(); return true; }
        if (!p.getOffHandStack().contains(DataComponentTypes.FOOD)) {
            int s = -1;
            for (int i = 0; i < 9; i++) if (p.getInventory().getStack(i).contains(DataComponentTypes.FOOD)) s = i;
            if (s < 0) return false;
            pause();
            int prev = p.getInventory().selectedSlot;
            p.getInventory().selectedSlot = s;
            p.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(s));
            p.networkHandler.sendPacket(new PlayerActionC2SPacket(
                PlayerActionC2SPacket.Action.SWAP_ITEMS_WITH_OFFHAND, BlockPos.ORIGIN, Direction.DOWN));
            p.getInventory().selectedSlot = prev;
            p.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(prev));
            return true;
        }
        pause();
        c.interactionManager.interactItem(p, Hand.OFF_HAND);
        status = "Jem";
        return true;
    }

    static void dropJunk(MinecraftClient c, ClientPlayerEntity p) {
        int n = 0;
        for (int i = 9; i < 45 && n < 3; i++) {
            if (JUNK.contains(p.playerScreenHandler.getSlot(i).getStack().getItem())) {
                c.interactionManager.clickSlot(0, i, 1, SlotActionType.THROW, p);
                n++;
            }
        }
    }

    /** @return true gdy nie ma już śmieci do przeniesienia */
    static boolean moveJunk(MinecraftClient c, ClientPlayerEntity p, GenericContainerScreen s) {
        int n = 0;
        for (Slot sl : s.getScreenHandler().slots) {
            Inventory inv = sl.inventory;
            if (inv == p.getInventory() && sl.hasStack() && JUNK.contains(sl.getStack().getItem())) {
                c.interactionManager.clickSlot(s.getScreenHandler().syncId, sl.id, 0, SlotActionType.QUICK_MOVE, p);
                if (++n >= 6) return false;
            }
        }
        return true;
    }

    static final Map<String, Pattern> PATS = new HashMap<>();

    static Pattern pattern(String regex) { return PATS.computeIfAbsent(regex, Pattern::compile); }

    static boolean isCaptcha(String text) {
        try { return !Config.I.captchaRegex.isBlank() && pattern(Config.I.captchaRegex).matcher(text).find(); }
        catch (Exception e) { return false; }
    }

    static void captchaStop() {
        stop();
        status = "CAPTCHA - przepisz ją i kliknij Start";
        MinecraftClient c = MinecraftClient.getInstance();
        c.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), 1f));
        if (c.player != null) c.player.sendMessage(Text.literal("[AutoSell] " + status), false);
    }

    /** "1 150", "12,50", "1.150,24", "1.2k" -> pełne dolary (w dół); -1 gdy się nie da. */
    static long parseMoney(String raw) {
        String s = raw.toLowerCase().replace(" ", "").replace("\u00a0", "").replaceAll("[.,]+$", "");
        long mult = 1;
        if (s.endsWith("k")) mult = 1_000; else if (s.endsWith("m")) mult = 1_000_000;
        if (mult > 1) s = s.substring(0, s.length() - 1);
        String frac = "";
        Matcher d = Pattern.compile("[.,](\\d{1,2})$").matcher(s);
        if (d.find()) { frac = d.group(1); s = s.substring(0, d.start()); }
        s = s.replaceAll("\\D", "");
        if (s.isEmpty()) return -1;
        try { return new BigDecimal(s + (frac.isEmpty() ? "" : "." + frac)).multiply(BigDecimal.valueOf(mult)).longValue(); }
        catch (NumberFormatException e) { return -1; }
    }

    public static void onChat(String msg) {
        if (msg.startsWith("[AutoSell]")) return;
        if (running && isCaptcha(msg)) { captchaStop(); return; }
        try {
            Matcher m = pattern(Config.I.earningsRegex).matcher(msg);
            if (!m.find()) return;
            long v = parseMoney(m.group(1));
            if (v <= 0) return;
            if (running) session += v;
            Config.I.earnings.merge(LocalDate.now().toString(), v, Long::sum);
            Config.save();
            logShared(v);
        } catch (Exception ignored) {}
    }

    /** Wspólny plik dla wszystkich kont na tym komputerze. */
    static final Path SHARED = Path.of(System.getProperty("user.home"), ".autosell-zarobki.log");
    static long last24, last24At;

    static void logShared(long v) {
        try {
            Files.writeString(SHARED, System.currentTimeMillis() + " " + v + "\n",
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            last24At = 0;
        } catch (Exception ignored) {}
    }

    static long last24h() {
        long now = System.currentTimeMillis();
        if (now - last24At < 5_000) return last24;
        last24At = now;
        long sum = 0;
        try {
            for (String line : Files.readAllLines(SHARED)) {
                String[] a = line.split(" ");
                if (a.length == 2 && now - Long.parseLong(a[0]) < 86_400_000L) sum += Long.parseLong(a[1]);
            }
        } catch (Exception ignored) {}
        return last24 = sum;
    }

    static String fmt(long ms) {
        long s = ms / 1000;
        return String.format("%02d:%02d", s / 60, s % 60);
    }

    public static void renderHud(DrawContext g, RenderTickCounter tc) {
        if (!running) return;
        MinecraftClient c = MinecraftClient.getInstance();
        Config f = Config.I;
        long now = System.currentTimeMillis();
        String left = fmt(Math.max(0, nextSell - now));
        List<String> lines = new ArrayList<>();
        lines.add("AutoSell");
        lines.add("Sprzedaż za " + left);
        if (f.mods[1]) lines.add("Kosz za " + fmt(Math.max(0, nextTrash - now)));
        lines.add("Czas " + fmt(now - startMs));
        lines.add("Sesja " + AutoSellScreen.money(session));
        lines.add("24h " + AutoSellScreen.money(last24h()));
        int col = ((int) (f.hudAlpha * 255) << 24) | (Config.PALETTE[f.hudColor] & 0xFFFFFF);
        var m = g.getMatrices();
        m.push(); m.translate(g.getScaledWindowWidth() - 6, 6, 0); m.scale(f.hudScale, f.hudScale, 1);
        int y = 0;
        for (String line : lines) {
            g.drawText(c.textRenderer, line, -c.textRenderer.getWidth(line), y, col, true);
            y += 10;
        }
        m.pop();
    }
}
