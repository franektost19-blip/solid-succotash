package pl.autosell;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;
import java.util.*;

public class Config {
    public static final int[] PALETTE = {0xFF7C5CFF,0xFF4D8DFF,0xFF22D3EE,0xFF14B8A6,0xFF22C55E,0xFFA3E635,
                                         0xFFFACC15,0xFFFB923C,0xFFEF4444,0xFFEC4899,0xFFF2F2F2,0xFF8E9BAA};
    public static Config I = new Config();

    /** 0 = rudy, 1 = brodawki piekielne (zbieranie + sadzenie z powrotem) */
    public int mode = 0;
    /** Zasięg zbierania brodawek (w blokach) od miejsca, w którym kliknięto Start. */
    public int wartRange = 40;
    public List<String> ores = new ArrayList<>(List.of("iron"));
    public int sellMinutes = 5;
    /** 0 AutoEat, 1 Kosz, 2 Wyrzucanie śmieci, 3 Auto-wylog */
    public boolean[] mods = new boolean[4];
    public int[] binds = {-1, -1, -1, -1};
    public int guiColor = 11, hudColor = 10;
    public float guiScale = 1f, guiAlpha = 0.9f, hudScale = 1f, hudAlpha = 0.7f;
    /** Dopasuj do wiadomości serwera o sprzedaży; grupa 1 = kwota. */
    public String earningsRegex = "(?i)(?:sprzedano|zarobi|otrzyma|\\+)\\D{0,40}?([0-9][0-9 .,]*)\\s*\\$";
    /* Komendy i wzorce zależą od serwera - sprawdź je w grze. Pusta komenda wyłącza krok. */
    public String sellCommand = "sell all";
    /** Jeśli komenda sprzedaży otwiera okno: kliknij przedmiot o nazwie zawierającej ten tekst. */
    public String sellButton = "sprzedaj wszystko";
    /** Wykrycie captchy zatrzymuje bota. */
    public String captchaRegex = "(?i)(captcha|kapcz|przepisz)";
    public TreeMap<String, Long> earnings = new TreeMap<>();

    static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("autosell.json"); }

    public static void load() {
        try { if (Files.exists(file())) I = new Gson().fromJson(Files.readString(file()), Config.class); }
        catch (Exception ignored) {}
        if (I == null) I = new Config();
    }

    public static void save() {
        try { Files.writeString(file(), new GsonBuilder().setPrettyPrinting().create().toJson(I)); }
        catch (Exception ignored) {}
    }
}
