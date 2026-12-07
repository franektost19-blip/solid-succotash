package pl.autosell;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.DoubleConsumer;

public class AutoSellScreen extends Screen {
    static final int W = 340, H = 212, X0 = 80, X1 = 330;
    static final int TXT = 0xFFE8E8EE, DIM = 0xFF8A8A99;
    static final String[] TABS = {"Kopanie", "Moduły", "Zarobki", "Wygląd"};
    static final Item[] ICONS = {Items.IRON_PICKAXE, Items.REDSTONE_TORCH, Items.EMERALD, Items.PAINTING};
    static final String[][] ORES = {{"iron","Żelazo"},{"copper","Miedź"},{"coal","Węgiel"},{"diamond","Diament"},
                                    {"redstone","Redstone"},{"lapis","Lapis"},{"quartz","Kwarc"}};
    static final String[][] MODS = {
        {"AutoEat", "Je z drugiej ręki, gdy głód spadnie do 3 kresek"},
        {"Kosz", "Wrzuca śmieci do /kosz co 20 minut"},
        {"Wyrzucanie śmieci", "Wyrzuca śmieci co 5 s podczas kopania"},
        {"Auto-wylog", "Wylogowanie przy życiu poniżej 1,5 serca"}};

    record Hit(int x, int y, int w, int h, Runnable click, DoubleConsumer slide) {}
    final List<Hit> hits = new ArrayList<>();
    int tab; Hit active; int hoverMod = -1; float mx, my;

    public AutoSellScreen() { super(Text.literal("AutoSell")); }
    @Override public boolean shouldPause() { return false; }

    // ---------- rysowanie ----------
    void txt(DrawContext g, String s, int x, int y, int c) { g.drawText(textRenderer, s, x, y, c, false); }
    void txtR(DrawContext g, String s, int xr, int y, int c) { txt(g, s, xr - textRenderer.getWidth(s), y, c); }
    void box(DrawContext g, int x, int y, int w, int h, int c) {
        g.fill(x, y, x + w, y + 1, c); g.fill(x, y + h - 1, x + w, y + h, c);
        g.fill(x, y, x + 1, y + h, c); g.fill(x + w - 1, y, x + w, y + h, c);
    }
    void hit(int x, int y, int w, int h, Runnable r) { hits.add(new Hit(x, y, w, h, r, null)); }
    boolean over(int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    void button(DrawContext g, String label, int x, int y, int w, int h, boolean sel, int acc, Runnable r) {
        g.fill(x, y, x + w, y + h, sel ? 0x40FFFFFF : over(x, y, w, h) ? 0x28FFFFFF : 0x18FFFFFF);
        box(g, x, y, w, h, sel ? acc : 0x30FFFFFF);
        txt(g, label, x + (w - textRenderer.getWidth(label)) / 2, y + (h - 8) / 2, TXT);
        hit(x, y, w, h, r);
    }

    void slider(DrawContext g, int x, int y, int w, double frac, int acc, DoubleConsumer set) {
        g.fill(x, y + 3, x + w, y + 6, 0x40FFFFFF);
        g.fill(x, y + 3, x + (int) (w * frac), y + 6, acc);
        int kx = x + (int) (w * frac);
        g.fill(kx - 2, y, kx + 2, y + 9, 0xFFF2F2F2);
        hits.add(new Hit(x, y - 2, w, 12, null, set));
    }

    void swatches(DrawContext g, int y, int selected, java.util.function.IntConsumer pick) {
        for (int i = 0; i < Config.PALETTE.length; i++) {
            int x = X0 + i * 21;
            g.fill(x, y, x + 18, y + 14, Config.PALETTE[i]);
            if (i == selected) box(g, x - 1, y - 1, 20, 16, 0xFFFFFFFF);
            final int k = i;
            hit(x, y, 18, 14, () -> pick.accept(k));
        }
    }

    void head(DrawContext g, String t, String sub) {
        g.drawText(textRenderer, Text.literal(t).formatted(Formatting.BOLD), X0, 10, TXT, false);
        txt(g, sub, X0, 22, DIM);
    }

    /** Podpis pod logo: adres serwera, na którym aktualnie jesteś. */
    void serverLabel(DrawContext g) {
        String t = Bot.server();
        int maxW = 76;
        if (textRenderer.getWidth(t) > maxW) t = textRenderer.trimToWidth(t, maxW - textRenderer.getWidth("…")) + "…";
        var m = g.getMatrices();
        m.push(); m.translate(12, 18.5f, 0); m.scale(0.75f, 0.75f, 1);
        txt(g, t, 0, 0, DIM);
        m.pop();
    }

    static String money(long v) { return String.format("%,d", v).replace(',', ' ') + "$"; }

    @Override
    public void render(DrawContext g, int mxI, int myI, float delta) {
        Config f = Config.I; float s = f.guiScale;
        mx = (float) ((mxI - width / 2.0) / s + W / 2.0); my = (float) ((myI - height / 2.0) / s + H / 2.0);
        hits.clear(); hoverMod = -1;
        var m = g.getMatrices();
        m.push(); m.translate(width / 2f, height / 2f, 0); m.scale(s, s, 1); m.translate(-W / 2f, -H / 2f, 0);
        int a = (int) (f.guiAlpha * 255) << 24, acc = Config.PALETTE[f.guiColor];
        g.fill(0, 0, W, H, a | 0x0F0F17); g.fill(0, 0, 70, H, a | 0x08080D);
        box(g, 0, 0, W, H, 0x40FFFFFF);
        g.fill(6, 8, 8, 24, acc);
        g.drawText(textRenderer, Text.literal("AUTOSELL").formatted(Formatting.BOLD), 12, 8, TXT, false);
        serverLabel(g);
        for (int i = 0; i < 4; i++) {
            int y = 40 + i * 26;
            if (i == tab) { g.fill(4, y, 66, y + 22, 0x30FFFFFF); g.fill(4, y, 6, y + 22, acc); }
            else if (over(4, y, 62, 22)) g.fill(4, y, 66, y + 22, 0x14FFFFFF);
            g.drawItem(new ItemStack(ICONS[i]), 9, y + 3);
            txt(g, TABS[i], 29, y + 7, i == tab ? TXT : DIM);
            final int k = i; hit(4, y, 62, 22, () -> { tab = k; });
        }
        g.fill(8, H - 16, 14, H - 10, Bot.running ? 0xFF22C55E : 0xFF6B7280);
        txt(g, Bot.running ? "Działa" : "Stop", 20, H - 17, Bot.running ? TXT : DIM);
        switch (tab) { case 0 -> mining(g, f, acc); case 1 -> modules(g, f, acc);
                       case 2 -> earnings(g, f); default -> look(g, f, acc); }
        m.pop();
    }

    void mining(DrawContext g, Config f, int acc) {
        head(g, "Kopanie", f.mode == 1 ? "Brodawki piekielne i automatyczna sprzedaż" : "Rudy i automatyczna sprzedaż");
        int hw = (X1 - X0 - 4) / 2;
        button(g, "Rudy", X0, 33, hw, 16, f.mode == 0, acc, () -> f.mode = 0);
        button(g, "Brodawki", X0 + hw + 4, 33, hw, 16, f.mode == 1, acc, () -> f.mode = 1);
        if (f.mode == 0) {
            for (int i = 0; i < ORES.length; i++) {
                final String id = ORES[i][0];
                button(g, ORES[i][1], X0 + (i % 4) * 64, 56 + (i / 4) * 24, 58, 20, f.ores.contains(id), acc,
                    () -> { if (!f.ores.remove(id)) f.ores.add(id); });
            }
            txt(g, "Kliknij rudy, które mają być kopane", X0, 101, DIM);
        } else {
            g.fill(X0, 54, X1, 106, 0x18FFFFFF); box(g, X0, 54, X1 - X0, 52, 0x30FFFFFF);
            txt(g, "Zbiera dojrzałe i sadzi z powrotem", X0 + 6, 59, TXT);
            txt(g, "Stań przy polu, wymaga piasku dusz", X0 + 6, 70, DIM);
            txt(g, "Zasięg od miejsca Startu", X0 + 6, 83, TXT); txtR(g, f.wartRange + " bl.", X1 - 6, 83, DIM);
            slider(g, X0 + 6, 94, X1 - X0 - 12, (f.wartRange - 10) / 86.0, acc, v -> f.wartRange = 10 + (int) Math.round(v * 86));
        }
        txt(g, "Sprzedaż co", X0, 118, TXT); txtR(g, f.sellMinutes + " min", X1, 118, DIM);
        slider(g, X0, 132, X1 - X0, (f.sellMinutes - 5) / 55.0, acc, v -> f.sellMinutes = 5 + (int) Math.round(v * 55));
        button(g, Bot.running ? "Stop" : "Start", X0, 156, X1 - X0, 20, Bot.running, Bot.running ? 0xFFEF4444 : acc,
            () -> { if (Bot.running) Bot.stop(); else Bot.start(); });
        txt(g, "Status", X0, 186, DIM); txt(g, Bot.status, X0 + 40, 186, TXT);
    }

    void modules(DrawContext g, Config f, int acc) {
        head(g, "Moduły", "Automatyzacje");
        for (int i = 0; i < 4; i++) {
            int y = 38 + i * 30;
            boolean hov = over(X0, y, X1 - X0, 26);
            if (hov) hoverMod = i;
            g.fill(X0, y, X1, y + 26, 0x18FFFFFF); if (hov) box(g, X0, y, X1 - X0, 26, 0x60FFFFFF);
            txt(g, MODS[i][0], X0 + 6, y + 5, TXT); txt(g, MODS[i][1], X0 + 6, y + 15, DIM);
            int k = f.binds[i];
            String key = k > 0 ? InputUtil.fromKeyCode(k, 0).getLocalizedText().getString() : "-";
            txtR(g, "[" + key + "]", X1 - 42, y + 9, DIM);
            int tx = X1 - 34; boolean on = f.mods[i];
            g.fill(tx, y + 7, tx + 28, y + 19, on ? acc : 0x40FFFFFF);
            g.fill(on ? tx + 16 : tx + 2, y + 9, on ? tx + 26 : tx + 12, y + 17, 0xFFF2F2F2);
            final int idx = i; hit(tx, y, 34, 26, () -> Bot.toggleMod(idx));
        }
        button(g, "Wrzuć śmieci do kosza teraz", X0, 162, X1 - X0, 18, false, acc, Bot::trashNow);
        txt(g, "Bind: najedź na moduł i naciśnij klawisz (Backspace usuwa).", X0, 186, DIM);
        txt(g, "Bindy działają po kliknięciu Start.", X0, 197, DIM);
    }

    void earnings(DrawContext g, Config f) {
        head(g, "Zarobki", "Dzienne zarobki");
        DateTimeFormatter fm = DateTimeFormatter.ofPattern("dd.MM.yyyy");
        String today = LocalDate.now().toString();
        long total = f.earnings.values().stream().mapToLong(Long::longValue).sum();
        int[] xs = {X0, X0 + 128};
        for (int i = 0; i < 2; i++) {
            g.fill(xs[i], 38, xs[i] + 122, 72, 0x18FFFFFF); box(g, xs[i], 38, 122, 34, 0x30FFFFFF);
            txt(g, i == 0 ? "Dzisiaj" : "Łącznie", xs[i] + 6, 43, DIM);
            txtR(g, i == 0 ? LocalDate.now().format(fm) : "wszystkie dni", xs[i] + 116, 43, DIM);
            txt(g, money(i == 0 ? f.earnings.getOrDefault(today, 0L) : total), xs[i] + 6, 57, TXT);
        }
        txt(g, "Historia dzienna", X0, 82, TXT);
        int y = 96;
        for (var e : f.earnings.descendingMap().entrySet()) {
            if (y > 190) break;
            g.fill(X0, y - 2, X1, y + 11, 0x10FFFFFF);
            txt(g, LocalDate.parse(e.getKey()).format(fm), X0 + 4, y, TXT);
            if (e.getKey().equals(today)) txt(g, "dzisiaj", X0 + 62, y, DIM);
            txtR(g, money(e.getValue()), X1 - 4, y, TXT);
            y += 15;
        }
    }

    void look(DrawContext g, Config f, int acc) {
        head(g, "Wygląd", "Kolory, rozmiar, przezroczystość");
        txt(g, "Interfejs (GUI)", X0, 36, TXT); txtR(g, "kolor", X1, 36, DIM);
        swatches(g, 47, f.guiColor, i -> f.guiColor = i);
        txt(g, "Rozmiar interfejsu", X0, 68, TXT); txtR(g, (int) (f.guiScale * 100) + "%", X1, 68, DIM);
        slider(g, X0, 79, X1 - X0, f.guiScale - 0.5, acc, v -> f.guiScale = 0.5f + (float) v);
        txt(g, "Przezroczystość interfejsu", X0, 94, TXT); txtR(g, (int) (f.guiAlpha * 100) + "%", X1, 94, DIM);
        slider(g, X0, 105, X1 - X0, (f.guiAlpha - 0.2) / 0.8, acc, v -> f.guiAlpha = 0.2f + 0.8f * (float) v);
        txt(g, "Timer (HUD)", X0, 126, TXT); txtR(g, "kolor", X1, 126, DIM);
        swatches(g, 137, f.hudColor, i -> f.hudColor = i);
        txt(g, "Rozmiar timera", X0, 158, TXT); txtR(g, (int) (f.hudScale * 100) + "%", X1, 158, DIM);
        slider(g, X0, 169, X1 - X0, f.hudScale - 0.5, acc, v -> f.hudScale = 0.5f + (float) v);
        txt(g, "Przezroczystość timera", X0, 184, TXT); txtR(g, (int) (f.hudAlpha * 100) + "%", X1, 184, DIM);
        slider(g, X0, 195, X1 - X0, (f.hudAlpha - 0.3) / 0.7, acc, v -> f.hudAlpha = 0.3f + 0.7f * (float) v);
    }

    // ---------- wejście ----------
    void conv(double x, double y) {
        float s = Config.I.guiScale;
        mx = (float) ((x - width / 2.0) / s + W / 2.0); my = (float) ((y - height / 2.0) / s + H / 2.0);
    }

    @Override
    public boolean mouseClicked(double x, double y, int b) {
        if (b != 0) return super.mouseClicked(x, y, b);
        conv(x, y);
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (over(h.x, h.y, h.w, h.h)) {
                if (h.click != null) h.click.run();
                if (h.slide != null) { active = h; h.slide.accept(MathHelper.clamp((mx - h.x) / h.w, 0, 1)); }
                Config.save();
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int b, double dx, double dy) {
        if (active == null) return false;
        conv(x, y);
        active.slide.accept(MathHelper.clamp((mx - active.x) / active.w, 0, 1));
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int b) { active = null; Config.save(); return true; }

    @Override
    public boolean keyPressed(int k, int sc, int mod) {
        Config f = Config.I;
        if (tab == 1 && hoverMod >= 0 && k != GLFW.GLFW_KEY_ESCAPE) {
            f.binds[hoverMod] = k == GLFW.GLFW_KEY_BACKSPACE ? -1 : k;
            Config.save();
            return true;
        }
        return super.keyPressed(k, sc, mod);
    }

    @Override public void close() { Config.save(); super.close(); }
}
