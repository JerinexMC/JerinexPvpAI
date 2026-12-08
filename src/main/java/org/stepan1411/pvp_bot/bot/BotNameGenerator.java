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
        "LevaroJG", "Louvrt", "Lunanian", "mrgamingggg", "PizzaIssGreat",
        "Purplegerple", "retiredlowtier5", "soldierOwlui", "Swift_y_", "TenisnTheGreat2",
        "Turtiled", "YunaTheTsundere", "23Astro", "brhh", "Cavoryn",
        "CrisperZoo", "dj_trainx", "Gybee_", "mandycutter", "QXZIFY",
        "Sealzzzzzz", "Tashyy7x", "Tazarr", "Xltimate", "Bxziq",
        "CuriousNick", "Delusion1234", "derpyszn", "frdeluxe", "ftamelia",
        "Gladrin", "Grableiter", "Herucles", "Lxmine10", "MIYUKIII95",
        "Paxyxo", "PingCarry", "Progisek", "roken2", "SenseiStxr",
        "Sneapky", "testmasters67", "tmaruuu", "ykDavid", "Astricaly",
        "CatMenMert", "certier", "Code_Artouro", "DiatomicMars", "Garroe",
        "gp0z", "intellc", "Lt3Abuser", "smoepe1", "TheAncientBird",
        "TsunderePG", "unludag", "WoodsyZ", "WrinklyWrist", "31kk",
        "Do1fin", "DuckTheElf", "GrapeTech", "ihatemetoo", "Jamy1111",
        "KvrsdOnTheHUB", "plagq", "qelv", "BIRD0L", "Deivi_17",
        "DingDongDivy", "Ficah", "jetdoo", "JollyDyro", "Komarururu",
        "LovesDumb", "maxpvp1", "MoggedByPupik", "mrdarkbob2", "Nizyi",
        "prounced", "Regulus_Corrneas", "Rinayy", "Ry3dr", "StaryKocur_",
        "Tokyuo", "Vireh", "darylav", "DinoBoyBrody", "Encali",
        "evonv4", "ImSpezy", "Ispanya", "RyZezsz", "Samplist",
        "Sonicfy", "VoidS1ar", "Dexterical", "Dictator_Burger", "fraudt2",
        "K4nyeW3st", "L0stare", "loshiecutefemboy", "meakzy_fr", "Pikachu809",
        "prayls", "Reboww", "Srian", "synthesisthirtyy", "Triphon",
        "vooti2", "_abyxs", "Ameliieee", "BlurMcc", "BlvckWlf",
        "Conruptus", "dandan567567", "FlashySmashy", "fuzionxd", "Ggc69",
        "Starvingg", "Sularra", "Tihim", "Vexorae", "VROHY87",
        "vtnoo", "Yesmone", "YotiTML", "_NetherKnight_", "483_",
        "A5AH1", "BabaSlayerr", "Campatle", "FestiveSaturnn", "geremy0611",
        "Jkplayzminecraft", "Kelengg", "Lyvone", "n0tArL", "OhOhOhGotagaa",
        "Peachif", "PlutoMonkey_", "slarion", "Sqxshyy", "Xorbitol",
        "_murplz", "2xrl", "4holding", "DamStan", "FlameTails",
        "forgotteninhell", "hi_hihi", "ImYarvionLovsMao", "jzkxy", "keepingsecretz",
        "KoskataBG_11", "L0vzy", "Mystery_Assassin", "qocj", "REG_MI",
        "reverslzzz", "syxlst1c", "V2le", "Wertyyyyyy", "YoTangos",
        "Zauqer", "Zukkoz", "__tmk", "_Hydraa_", "EibmozNPC",
        "Falk_o", "GorylBary", "ImNotPistonss", "ItsChimo", "ItzEggmanFan",
        "Julien_259", "k7ei", "kuqx_", "LaUHCGoat", "Leathium_",
        "milooqp", "nicolacabra", "Nirvona", "notJJ1", "PhoenixDuo",
        "Pingvino_", "sharklounge", "somapp", "staxVT_", "Styzee",
        "Trickeryy", "WoodenTable_", "Yahkhez", "Ypinkyz", "_4r1s",
        "_loaff", "1srap", "7okzl", "AlwaysAM", "becurst",
        "breaker_mc", "BudyThundaStruck", "dumbflux", "Fadence_", "frezhie",
        "fwnethpot", "Hopesita", "ht1minecraft", "IkeTM", "JackIsAJack",
        "KhaoticW", "Krisinator", "l2ner", "limefruit", "mestredoppg",
        "OndraMax", "PANCAKES00001", "qfol", "twlio", "vikIsJustaBebe",
        "wfosTinkyWinky", "Xwqz", "Zyndon", "2Doggo", "6Vfd",
        "Aim_Mango", "AlexOinks", "aydden_", "BABYFIUFIUSMILK", "cheaterlists",
        "DsmpOwner", "Grableiter123", "Gravy58", "HabachiHarry692", "Hissaelion",
        "Lucky_Vynnel", "matboo23", "mqnhunt", "Nesill", "Normu",
        "MaXiCbUnNY", "MommyMioHaimiya", "MrGweens", "Pchess", "PMU__",
        "qxwk", "Qxy_fv", "razorstab", "Reddogz", "RigelKen",
        "S4lmonT", "Scolls", "ShafyX", "Sigma_Momme", "Skywolf420",
        "SpookyYelekc1", "spprnova", "Stiggy70", "Thunderraptor972", "tyler_durden14",
        "y2kmariaalt", "ZaMeister_", "24diaw", "3frxn3", "404Ghxst",
        "Burgerboi234", "Craft1er", "DeadFlames_", "DoomedBread", "FrwostXD",
        "GekkeFanboy", "iFranSw", "ImmortalBunny", "Jaddy27", "Jak_Black96",
        "kiyotaka_12", "LeaderCrowner", "LegalManx5891", "matupaput", "MrDragon1499",
        "Noam0606", "Origami62", "overpax1", "paradoxwithin", "q68u",
        "reconexxion", "spllxxsh", "SuchFerocity", "swordsgo", "TheBasaltDelta",
        "TheSaral", "Thorstormbraker", "tuffername", "Turkigeneral", "ViroveX_",
        "WafflingHD", "Zenith1207", "_gLovo", "21FHD", "ARicI0",
        "b9mbb", "BabaAmin", "BackupLane95", "Bayleis20_09", "bellen",
        "Elyas15", "Esquentar", "EyeOfPah", "Flxwlezzz", "Fri3ndOfJilin",
        "gaidukass"
    };

    static {
        initializeParts();
        loadSpecialNames();
    }

    private static void loadSpecialNames() {
        long currentTime = System.currentTimeMillis();
        if (specialNamesLoaded && (currentTime - lastLoadTime) < RELOAD_INTERVAL) {
            return;
        }

        try {
            System.out.println("[PVP Bot] Trying to load special names from URL: " + SPECIAL_NAMES_URL);
            String json = downloadJson(SPECIAL_NAMES_URL);
            if (json != null && parseSpecialNames(json)) {
                System.out.println("[PVP Bot] Successfully loaded special names from URL");
                specialNamesLoaded = true;
                lastLoadTime = currentTime;
                return;
            }
        } catch (Exception e) {
            System.out.println("[PVP Bot] Failed to load from URL: " + e.getMessage());
        }

        if (!specialNamesLoaded) {
            try {
                System.out.println("[PVP Bot] Loading special names from local resources");
                InputStream stream = BotNameGenerator.class.getResourceAsStream("/special_names.json");
                if (stream != null) {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(stream));
                    StringBuilder json = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        json.append(line);
                    }
                    reader.close();

                    if (parseSpecialNames(json.toString())) {
                        System.out.println("[PVP Bot] Successfully loaded special names from resources");
                        specialNamesLoaded = true;
                        lastLoadTime = currentTime;
                        return;
                    }
                }
            } catch (Exception e) {
                System.out.println("[PVP Bot] Failed to load from resources: " + e.getMessage());
            }

            System.out.println("[PVP Bot] Using default special names");
            specialNames.add("nantag");
            specialNames.add("Stepan1411");
            spawnChance = 10;
            specialNamesLoaded = true;
            lastLoadTime = currentTime;
        }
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

        for (int attempt = 0; attempt < 100; attempt++) {
            String name = generateName();
            if (name.length() <= 16 && !existingBots.contains(name)) {
                return name;
            }
        }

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
