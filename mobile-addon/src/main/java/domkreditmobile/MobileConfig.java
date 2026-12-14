package domkreditmobile;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Настройки аддона: config/domkredit-mobile.json.
 *
 * mode: "auto" — мобильные оптимизации включаются только на Android,
 *       "on"   — всегда (например, слабый ноутбук),
 *       "off"  — никогда (остаются только улучшения сенсорного ввода телефона).
 */
public final class MobileConfig {
    public String _readme = "mode: auto|on|off. Механики мода не меняются: только ввод и нагрузка.";
    public String mode = "auto";

    // --- Сенсорный ввод в смартфоне мода ---
    /** Прокрутка телефона перетаскиванием одним пальцем (и мышью). */
    public boolean touchScroll = true;
    /** Инерция прокрутки после свайпа. */
    public boolean flingScroll = true;
    /** Насколько (в пикселях интерфейса телефона) расширять зону нажатия кнопок для пальца. */
    public int touchSlop = 5;
    /** Сколько пикселей нужно протянуть, чтобы нажатие стало прокруткой. */
    public int dragThreshold = 3;
    /** Кнопка «Назад» Android (= ESC) листает страницы телефона назад, а не закрывает его. */
    public String backNavigates = "auto";

    /** Подсказки над хотбаром, пока мод проектирует дороги, метро и электричку, и сообщение, где вокзал. */
    public boolean statusMessages = true;

    // --- Нагрузка (действует, когда мобильный режим активен) ---
    /** Потоки для расчёта рельефа дорог (оригинал: до 6). */
    public int terrainThreads = 2;
    /** Бюджет стройки дорог за тик, мс (оригинал 8). */
    public int roadBudgetMs = 4;
    /** Бюджет стройки метро за тик, мс (оригинал 12). */
    public int metroBudgetMs = 5;
    /** Бюджет работ электрички/города за тик, мс (оригинал 14). */
    public int railBudgetMs = 6;
    /** Дальность отрисовки путей метро, блоков (оригинал 84). */
    public int metroTrackDistance = 64;
    /** Дальность отрисовки путей электрички в каждую сторону, блоков (оригинал 140). */
    public int railTrackDistance = 100;

    // --- Отрисовка интерфейса (визуально идентично оригиналу) ---
    /** Иконки телефона рисуются полосами, а не по пикселю. */
    public boolean fastIcons = true;
    /** Фото домов в каталоге кэшируются в текстуру вместо тысяч прямоугольников. */
    public boolean photoTextures = true;
    /** Линии карты GPS рисуются меньшим числом квадратиков. */
    public boolean fastGpsLines = true;

    private static MobileConfig instance;

    public static MobileConfig get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    public static void reload() {
        instance = load();
    }

    /** Активны ли мобильные оптимизации нагрузки. */
    public boolean perfActive() {
        return switch (mode.toLowerCase(Locale.ROOT)) {
            case "on", "true", "always" -> true;
            case "off", "false", "never" -> false;
            default -> Platform.isAndroid();
        };
    }

    public boolean backNavigatesActive() {
        return switch (backNavigates.toLowerCase(Locale.ROOT)) {
            case "on", "true", "always" -> true;
            case "off", "false", "never" -> false;
            default -> Platform.isAndroid();
        };
    }

    public long budgetNs(long originalNs, int mobileMs) {
        if (!perfActive()) {
            return originalNs;
        }
        return Math.min(originalNs, mobileMs * 1_000_000L);
    }

    private static MobileConfig load() {
        Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        Path file = FabricLoader.getInstance().getConfigDir().resolve("domkredit-mobile.json");
        MobileConfig c = null;
        try {
            if (Files.exists(file)) {
                c = gson.fromJson(Files.readString(file, StandardCharsets.UTF_8), MobileConfig.class);
            }
        } catch (IOException | RuntimeException e) {
            DomKreditMobile.LOGGER.warn("domkredit-mobile.json повреждён, беру настройки по умолчанию", e);
            c = null;
        }
        if (c == null) {
            c = new MobileConfig();
        }
        if (c.mode == null) c.mode = "auto";
        if (c.backNavigates == null) c.backNavigates = "auto";
        c.touchSlop = clamp(c.touchSlop, 0, 16);
        c.dragThreshold = clamp(c.dragThreshold, 1, 20);
        c.terrainThreads = clamp(c.terrainThreads, 1, 6);
        c.roadBudgetMs = clamp(c.roadBudgetMs, 1, 8);
        c.metroBudgetMs = clamp(c.metroBudgetMs, 1, 12);
        c.railBudgetMs = clamp(c.railBudgetMs, 1, 14);
        c.metroTrackDistance = clamp(c.metroTrackDistance, 24, 84);
        c.railTrackDistance = clamp(c.railTrackDistance, 40, 140);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, gson.toJson(c), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
        return c;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
