package org.stepan1411.pvp_bot.bot;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BotNameGenerator {

    private static final List<String> PREFIXES = new ArrayList<>();
    private static final List<String> SUFFIXES = new ArrayList<>();
    private static final Random random = new Random();

    private static final String SPECIAL_NAMES_URL = "https://stepan1411.github.io/pvp-bot-fabric/special_names.json";

    private static List<String> specialNames = new ArrayList<>();
    private static int spawnChance = 10;
    private static boolean specialNamesLoaded = false;
    private static long lastLoadTime = 0;
    private static final long RELOAD_INTERVAL = 60000;

    private static final Pattern CAMEL_CASE = Pattern.compile("([A-Z][a-z0-9]+)");

    private static final String[] BASE_NAMES = {
        "h1shm",
        "Igorsoon",
        "isvaria",
        "ItsJustPickles",
        "ItzDarG",
        "JfegTheFish",
        "Kokiller400",
        "Krasyto",
        "L0YqL",
        "LoonyDood",
        "Maaaxxe",
        "Minionity",
        "Netwax",
        "obvSimon",
        "owolol",
        "Protecticn",
        "rnxlw",
        "Skielito",
        "Sooopa",
        "Spartac",
        "TinosFN",
        "Txvosi",
        "Wasoko",
        "wHolding",
        "XmasRene",
        "yQew",
        "zeqossHQ",
        "zeuxi",
        "zJrue1",
        "aizuwkmts",
        "AndraprapFan",
        "aotumn",
        "cheeseburger556",
        "cindorex",
        "djthreeyearcoma",
        "dremys",
        "fG0D",
        "g3nk",
        "H2Ocean",
        "Ht1Elytra",
        "Ice_Mellow",
        "ignStormz",
        "Jaszim",
        "JsMijo",
        "Kansas2g",
        "Kqthup",
        "Lmsmen",
        "Niblox",
        "pbukle",
        "phixal",
        "RustyTomaToe",
        "sigmamogohiorizz",
        "StormDysonB",
        "ThyBlessedMaiden",
        "EU",
        "VetolzHQ",
        "_Psl",
        "AvoidMyKB",
        "b0b4o",
        "Baboo_BapBaboo",
        "Baltiyata",
        "belossom",
        "BlobFish65",
        "bondski",
        "ccsds",
        "CustomSkin",
        "DjCannibal",
        "doosZ",
        "Ducickion",
        "emirreaser",
        "Freel00k",
        "gnmi",
        "grailll",
        "Ichlka",
        "Ipotforfun",
        "ItsWildy",
        "JsPutter",
        "JsSumo",
        "Kes__",
        "KittyTheTsundere",
        "legitye",
        "Leistungsdruck",
        "lowpsl",
        "MrJ1mm",
        "nicfreeze22",
        "Nxow",
        "Rmaithi",
        "rwzst",
        "Ry0xxx",
        "ryan_pendek",
        "skxllie_",
        "SnappysquireHQ",
        "Stummpss",
        "TugMaster21",
        "WoodieMC",
        "ZoidLOL",
        "_Chrislee",
        "_Comfyy",
        "_Dr4co",
        "_icyblock_",
        "_Woodle",
        "_Zariah",
        "CoreyCarp",
        "Frqenzy",
        "gurbz_",
        "HalloItzM3",
        "HighTierM0rtal",
        "itvMoon",
        "LSG69",
        "ny0xx_",
        "ogstrx",
        "resauxe",
        "restoringss",
        "ThatByzantium",
        "Unroles",
        "uwugamergirl26",
        "vajico901",
        "Wokezlol",
        "zFuse",
        "_2by",
        "9ady",
        "poop76",
        "pwipe",
        "raywae",
        "RealGoodCoder",
        "rexielpasha",
        "Skanderbeng",
        "Soumynona",
        "Storzm",
        "Struxel",
        "sunawave",
        "swaggyypoo",
        "Swinz_",
        "Thashanth",
        "TheBlueScreen",
        "ticklemyfeetpls",
        "tokarka123",
        "triplesixhearts",
        "U3_0",
        "Unernannter",
        "WawIsMyMommy",
        "Wxmn",
        "xAdson",
        "XeonQ1",
        "xroyl",
        "YVLbliss",
        "z1vex",
        "ZaSponge",
        "zBatman_",
        "zeatt",
        "ZennMajor",
        "_Ecl1psed",
        "_Melted",
        "2advance",
        "3thernal",
        "AccurateFW",
        "ApuaAffinity",
        "beanzel",
        "BM738_",
        "BobbyRoughman",
        "Chad2Pro_",
        "chargexx_",
        "chireoxylem_",
        "Cloqcks",
        "ClownCleave",
        "CobbleStoneJeff",
        "CookedWaffel",
        "Cxrtifiedx",
        "d8rk_",
        "demonlcal",
        "Electr1c_X",
        "Empiriix",
        "EntiiTX",
        "Faysbook",
        "FedLuxZ",
        "Freebbc",
        "fwsore",
        "G1lded_",
        "GlacierDragon",
        "GreenRanger066",
        "h8ko",
        "Havoidz",
        "idontusethisapp",
        "Inwashed",
        "JulioRrr",
        "karpion32",
        "Kazuki_Bw",
        "LeoTheBigBird",
        "NA", "KamQd", "astivez", "zivahlol", "JsK3", "_rax", "DogTM", "MeowMeowJavaIV", "qLimited", "josps"
    };

    static {
        initializeParts();
        loadSpecialNames();
    }

    private static void loadSpecialNames() {
        if (specialNamesLoaded) return;
        specialNames.clear();
        specialNames.addAll(Arrays.asList(SPECIAL_EFFECT_NAMES));
        spawnChance = 10;
        specialNamesLoaded = true;
        lastLoadTime = System.currentTimeMillis();
    }

    private static final String[] SPECIAL_EFFECT_NAMES = {
        "NA",
        "KamQd",
        "astivez",
        "zivahlol",
        "JsK3",
        "_rax",
        "DogTM",
        "MeowMeowJavaIV",
        "qLimited",
        "josps"
    };

    public static boolean isSpecialEffectName(String name) {
        return name != null && Arrays.asList(SPECIAL_EFFECT_NAMES).contains(name);
    }

    private static String downloadJson(String urlString) {
        try {
            URL url = new URL(urlString);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setRequestProperty("User-Agent", "PVP-Bot-Fabric");

            int responseCode = conn.getResponseCode();
            if (responseCode == 200) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
                reader.close();
                return response.toString();
            }
        } catch (Exception e) {

        }
        return null;
    }

    private static boolean parseSpecialNames(String json) {
        try {
            Gson gson = new Gson();
            JsonObject obj = gson.fromJson(json, JsonObject.class);

            if (obj.has("special_names") && obj.get("special_names").isJsonArray()) {
                specialNames.clear();
                obj.getAsJsonArray("special_names").forEach(element -> {
                    String name = element.getAsString();
                    if (name != null && !name.isEmpty() && name.length() <= 16) {
                        specialNames.add(name);
                    }
                });
            }

            if (obj.has("spawn_chance")) {
                spawnChance = obj.get("spawn_chance").getAsInt();
                if (spawnChance < 0) spawnChance = 0;
                if (spawnChance > 100) spawnChance = 100;
            }

            return !specialNames.isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    public static List<String> getSpecialNames() {
        return new ArrayList<>(specialNames);
    }

    public static int getSpawnChance() {
        return spawnChance;
    }

    private static void initializeParts() {
        Set<String> prefixSet = new HashSet<>();
        Set<String> suffixSet = new HashSet<>();

        for (String name : BASE_NAMES) {
            List<String> parts = splitCamelCase(name);
            if (parts.size() >= 2) {
                prefixSet.add(parts.get(0));
                suffixSet.add(parts.get(parts.size() - 1));
            } else if (parts.size() == 1 && parts.get(0).length() > 4) {
                prefixSet.add(parts.get(0));
            }
        }

        if (prefixSet.isEmpty()) {
            for (String name : BASE_NAMES) {
                if (name != null && !name.isEmpty()) {
                    prefixSet.add(name);
                }
            }
        }
        if (suffixSet.isEmpty()) {
            for (String name : BASE_NAMES) {
                if (name != null && !name.isEmpty()) {
                    suffixSet.add(name);
                }
            }
        }

        PREFIXES.addAll(prefixSet);
        SUFFIXES.addAll(suffixSet);
    }

    private static List<String> splitCamelCase(String name) {
        List<String> parts = new ArrayList<>();
        Matcher matcher = CAMEL_CASE.matcher(name);
        while (matcher.find()) {
            parts.add(matcher.group(1));
        }
        return parts;
    }

    public static String generateUniqueName() {
        boolean useSpecialNames = org.stepan1411.pvp_bot.bot.BotSettings.get().isUseSpecialNames();

        loadSpecialNames();

        Set<String> existingBots = BotManager.getAllBots();

        if (useSpecialNames && !specialNames.isEmpty() && random.nextInt(100) < spawnChance) {
            String specialName = specialNames.get(random.nextInt(specialNames.size()));
            if (!existingBots.contains(specialName)) {
                return specialName;
            }
        }

        String baseCandidate = pickUnusedBaseName(existingBots);
        if (baseCandidate != null) {
            return baseCandidate;
        }

        // Do not fall back to synthesized combinations: generated usernames must come
        // from the exact supplied name list. Use Bot<number> only after it is exhausted.
        for (int num = 1; num < 1000; num++) {
            String name = "Bot" + num;
            if (!existingBots.contains(name)) {
                return name;
            }
        }
        return "Bot" + System.currentTimeMillis() % 10000;
    }

    private static String pickUnusedBaseName(Set<String> existingBots) {
        if (BASE_NAMES.length == 0) {
            return null;
        }

        int start = random.nextInt(BASE_NAMES.length);
        for (int offset = 0; offset < BASE_NAMES.length; offset++) {
            String candidate = BASE_NAMES[(start + offset) % BASE_NAMES.length];
            if (candidate != null && !candidate.isEmpty() && candidate.length() <= 16 && !existingBots.contains(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private static String generateName() {
        if (!PREFIXES.isEmpty() && !SUFFIXES.isEmpty()) {
            for (int i = 0; i < 20; i++) {
                String prefix = PREFIXES.get(random.nextInt(PREFIXES.size()));
                String suffix = SUFFIXES.get(random.nextInt(SUFFIXES.size()));
                String name = prefix + suffix;
                if (name.length() <= 16) {
                    return name;
                }
            }
        }

        if (!PREFIXES.isEmpty()) {
            String prefix = PREFIXES.get(random.nextInt(PREFIXES.size()));
            if (prefix.length() > 12) prefix = prefix.substring(0, 12);
            return prefix + random.nextInt(1000);
        }

        return "Bot" + random.nextInt(1000);
    }
}
