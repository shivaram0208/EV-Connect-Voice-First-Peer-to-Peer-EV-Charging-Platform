package com.evconnect.voice;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rule-based understanding of spoken commands in English, Tamil, Hindi, Telugu, Kannada and Malayalam
 * (plus common romanised words). Latin words match whole words; Indian-script keywords match as stems.
 */
public class VoiceIntentParser {

    private static final Map<String, double[]> PLACES = new LinkedHashMap<>();
    static {
        place(11.0168, 76.9558, "coimbatore", "kovai", "கோயம்புத்தூர்", "கோவை", "कोयंबटूर");
        place(11.0183, 76.9674, "gandhipuram", "காந்திபுரம்");
        place(10.9925, 76.9614, "ukkadam", "உக்கடம்");
        place(11.0300, 77.0434, "peelamedu airport", "coimbatore airport");
        place(11.0250, 77.0020, "peelamedu", "பீளமேடு");
        place(10.8200, 77.0200, "kinathukadavu", "கிணத்துக்கடவு");
        place(10.6580, 77.0080, "pollachi", "பொள்ளாச்சி");
        place(11.1085, 77.3411, "tiruppur", "திருப்பூர்");
        place(11.3410, 77.7172, "erode", "ஈரோடு");
        place(11.6643, 78.1460, "salem", "சேலம்");
        place(13.0827, 80.2707, "chennai", "சென்னை", "चेन्नई");
        place(12.9716, 77.5946, "bengaluru", "bangalore", "பெங்களூர்", "बेंगलुरु", "ಬೆಂಗಳೂರು");
        place(17.3850, 78.4867, "hyderabad", "हैदराबाद", "హైదరాబాద్");
        place(19.0760, 72.8777, "mumbai", "मुंबई");
        place(28.6139, 77.2090, "delhi", "दिल्ली");
        place(9.9312, 76.2673, "kochi", "cochin", "കൊച്ചി");
    }

    private static void place(double lat, double lng, String... names) {
        for (String n : names) PLACES.put(n, new double[]{lat, lng});
    }

    private static final String NUM = "(\\d+(?:\\.\\d+)?)";
    private static final Pattern RADIUS = Pattern.compile(NUM + "\\s*-?\\s*(?:km|kms|kilomet|kilo met|கிலோ|கி\\.?மீ|किलो|कि\\.?मी|కిలో|ಕಿಲೋ|ಕಿ\\.?ಮೀ|കിലോ|കി\\.?മീ)");
    private static final Pattern HOURS = Pattern.compile(NUM + "\\s*(?:hours?|hrs?\\b|மணி ?நேர|घंट|గంటల|ಗಂಟೆಗಳ|മണിക്കൂർ)");
    private static final Pattern MINUTES = Pattern.compile("(\\d+)\\s*(?:minutes?|mins?\\b|நிமிட|मिनट|నిమిష|ನಿಮಿಷ|മിനിറ്റ്)");
    private static final Pattern CLOCK = Pattern.compile("(?:\\bat\\s+)?\\b(\\d{1,2})(?::(\\d{2}))?\\s*(a\\.?m\\.?|p\\.?m\\.?)(?![a-z])");
    private static final Pattern CLOCK_24 = Pattern.compile("\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b");
    private static final Pattern LOCAL_CLOCK = Pattern.compile("(\\d{1,2})\\s*(?:மணிக்கு|बजे|గంటలకు|ಗಂಟೆಗೆ|മണിക്ക്)");
    private static final Pattern PRICE = Pattern.compile("(?:under|below|less than|within ₹|max|maximum)\\s*(?:rs\\.?|₹|rupees)?\\s*" + NUM + "\\s*(?:rs|rupees|per|₹|/)");
    private static final Pattern PRICE_PREFIX = Pattern.compile("(?:under|below|less than)\\s*(?:rs\\.?|₹)\\s*" + NUM);
    private static final Pattern NUMBERED = Pattern.compile("(?:number|station|option|charger)\\s*(\\d{1,2})\\b");

    private static final String[][] NUMBER_WORDS = {
            {"one", "1"}, {"two", "2"}, {"three", "3"}, {"four", "4"}, {"five", "5"}, {"six", "6"}, {"seven", "7"},
            {"eight", "8"}, {"nine", "9"}, {"ten", "10"}, {"fifteen", "15"}, {"twenty", "20"}, {"thirty", "30"},
            {"fifty", "50"}, {"ஐந்து", "5"}, {"பத்து", "10"}, {"इரண்டு", "2"}, {"இரண்டு", "2"},
            {"पांच", "5"}, {"पाँच", "5"}, {"दस", "10"}, {"दो", "2"}
    };

    public VoiceCommand parse(String raw) {
        VoiceCommand c = new VoiceCommand();
        if (raw == null || raw.isBlank()) return c;
        String t = raw.toLowerCase(Locale.ROOT).trim();
        // Number words are only converted when a unit follows, so "the second one" stays a word.
        for (String[] w : NUMBER_WORDS) {
            t = t.replaceAll("(?<![\\p{L}\\p{M}])" + w[0]
                    + "(?=\\s*-?\\s*(?:km|kilomet|kilo|hour|minute|rupee|கிலோ|மணி|किलो|घंट))", w[1]);
        }
        t = t.replaceAll("\\bhalf an hour\\b", "30 minutes").replaceAll("\\ban hour\\b", "1 hour");

        readFilters(t, c);
        readTime(t, c);
        readPlace(t, c);
        c.ordinal = readOrdinal(t);
        c.intent = readIntent(t, c);
        return c;
    }

    private VoiceCommand.Intent readIntent(String t, VoiceCommand c) {
        if (has(t, "emergency", "sos", "accident", "breakdown", "stranded", "battery dead", "அவசர", "आपातकाल", "इमरजेंसी", "అత్యవసర", "ತುರ್ತು", "അടിയന്തര")) return VoiceCommand.Intent.EMERGENCY;
        if (has(t, "cancel", "ரத்து", "रद्द", "కాన్సిల్", "రద్దు", "ರದ್ದು", "റദ്ദാക്ക")) {
            return has(t, "booking", "reservation", "முன்பதிவ", "बुकिंग", "బుకింగ్", "ಬುಕಿಂಗ್", "ബുക്കിംഗ്")
                    ? VoiceCommand.Intent.CANCEL_BOOKING : VoiceCommand.Intent.DENY;
        }
        if (has(t, "my booking", "my bookings", "booking history", "my reservations", "என் முன்பதிவ", "எனது முன்பதிவ", "मेरी बुकिंग", "నా బుకింగ్", "ನನ್ನ ಬುಕಿಂಗ್", "എന്റെ ബുക്കിംഗ്")) return VoiceCommand.Intent.MY_BOOKINGS;
        if (has(t, "navigate", "directions", "direction", "take me", "route to", "வழி காட்ட", "வழிகாட்ட", "रास्ता", "ले चलो", "దారి", "ದಾರಿ", "വഴി കാണി")) return VoiceCommand.Intent.NAVIGATE;
        if (has(t, "book", "reserve", "முன்பதிவு செய்", "பதிவு செய்", "புக்", "बुक", "బుక్", "ಬುಕ್", "ബുക്ക്")) return VoiceCommand.Intent.BOOK;
        boolean searchWords = has(t, "find", "show", "search", "nearest", "nearby", "near", "charger", "chargers", "charging", "station", "stations", "where",
                "சார்ஜ", "நிலைய", "அருகில்", "காட்டு", "चार्ज", "स्टेशन", "नज़दीक", "नजदीक", "पास", "दिखा", "ఛార్జ", "చార్జ", "దగ్గర", "ಚಾರ್ಜ", "ಹತ್ತಿರ", "ചാർജ", "അടുത്ത");
        if (!searchWords) {
            if (has(t, "yes", "confirm", "okay", "ok", "sure", "go ahead", "haan", "ஆம்", "சரி", "ஆமா", "उறுதி", "உறுதி", "हाँ", "हां", "ठीक", "అవును", "సరే", "ಹೌದು", "ಸರಿ", "അതെ", "ശരി")) return VoiceCommand.Intent.CONFIRM;
            if (has(t, "no", "stop", "don't", "வேண்டாம்", "இல்லை", "नहीं", "मत", "వద్దు", "ಬೇಡ", "വേണ്ട")) return VoiceCommand.Intent.DENY;
            if (has(t, "help", "what can", "உதவி", "मदद", "సహాయం", "ಸಹಾಯ", "സഹായം")) return VoiceCommand.Intent.HELP;
        }
        boolean anyFilter = c.radiusKm != null || c.connector != null || c.kind != null || c.fastOnly
                || c.availableOnly || c.maxPrice != null || c.sort != null || c.placeName != null;
        return searchWords || anyFilter ? VoiceCommand.Intent.SEARCH : VoiceCommand.Intent.UNKNOWN;
    }

    private void readFilters(String t, VoiceCommand c) {
        Matcher m = RADIUS.matcher(t);
        if (m.find()) c.radiusKm = Double.parseDouble(m.group(1));
        m = PRICE.matcher(t);
        if (m.find()) c.maxPrice = Double.parseDouble(m.group(1));
        else if ((m = PRICE_PREFIX.matcher(t)).find()) c.maxPrice = Double.parseDouble(m.group(1));

        if (has(t, "ccs", "ccs2", "ccs 2")) c.connector = "CCS2";
        else if (has(t, "chademo")) c.connector = "CHADEMO";
        else if (has(t, "type 2", "type2", "type two")) c.connector = "TYPE2";
        else if (has(t, "gbt", "gb/t")) c.connector = "GBT";
        else if (has(t, "15a", "15 amp", "three pin", "3 pin", "3-pin", "socket")) c.connector = "SOCKET_15A";

        if (has(t, "private", "home charger", "home chargers", "தனியார்", "निजी", "प्राइवेट", "ప్రైవేట్", "ಖಾಸಗಿ", "സ്വകാര്യ")) c.kind = "PRIVATE";
        else if (has(t, "public", "பொது", "सार्वजनिक", "पब्लिक", "పబ్లిక్", "ಸಾರ್ವಜನಿಕ", "പൊതു")) c.kind = "PUBLIC";
        c.fastOnly = has(t, "fast", "rapid", "quick", "dc", "வேகமான", "வேக", "तेज़", "तेज", "ఫాస్ట్", "వేగ", "ವೇಗ", "അതിവേഗ");
        c.availableOnly = has(t, "available", "open now", "free now", "vacant", "காலியாக", "கிடைக்க", "उपलब्ध", "खाली", "అందుబాటు", "ಲಭ್ಯ", "ലഭ്യ");
        if (has(t, "cheap", "cheapest", "lowest price", "low cost", "மலிவ", "குறைந்த விலை", "सस्ता", "सस्ते", "చౌక", "ಅಗ್ಗ", "വില കുറഞ്ഞ")) c.sort = "PRICE";
        else if (has(t, "nearest", "closest", "அருகில", "அருகே", "पास", "नज़दीक", "नजदीक", "దగ్గర", "ಹತ್ತಿರ", "അടുത്ത")) c.sort = "DISTANCE";
        c.nearestOne = has(t, "nearest", "closest");
    }

    private void readTime(String t, VoiceCommand c) {
        int minutes = 0;
        Matcher m = HOURS.matcher(t);
        if (m.find()) minutes += (int) Math.round(Double.parseDouble(m.group(1)) * 60);
        m = MINUTES.matcher(t);
        if (m.find()) minutes += Integer.parseInt(m.group(1));
        if (minutes > 0) c.durationMin = minutes;

        if ((m = CLOCK.matcher(t)).find()) {
            int h = Integer.parseInt(m.group(1));
            if (h >= 1 && h <= 12) {
                c.hour = h % 12 + (m.group(3).startsWith("p") ? 12 : 0);
                c.minute = m.group(2) == null ? 0 : Math.min(59, Integer.parseInt(m.group(2)));
            }
        } else if ((m = CLOCK_24.matcher(t)).find()) {
            c.hour = Integer.parseInt(m.group(1));
            c.minute = Integer.parseInt(m.group(2));
        } else if ((m = LOCAL_CLOCK.matcher(t)).find()) {
            int h = Integer.parseInt(m.group(1));
            if (h <= 23) {
                boolean evening = has(t, "மாலை", "இரவு", "शाम", "रात", "సాయంత్రం", "ಸಂಜೆ", "വൈകുന്നേര");
                c.hour = evening && h < 12 ? h + 12 : h;
            }
        }
        c.tomorrow = has(t, "tomorrow", "நாளை", "कल", "రేపు", "ನಾಳೆ", "നാളെ");
    }

    private void readPlace(String t, VoiceCommand c) {
        for (Map.Entry<String, double[]> e : PLACES.entrySet()) {
            if (has(t, e.getKey())) {
                c.placeName = e.getKey();
                c.placeLat = e.getValue()[0];
                c.placeLng = e.getValue()[1];
                return;
            }
        }
    }

    private Integer readOrdinal(String t) {
        Matcher m = NUMBERED.matcher(t);
        if (m.find()) return Integer.parseInt(m.group(1));
        if (has(t, "first", "1st", "முதல்", "पहला", "पहले", "पहली", "మొదటి", "ಮೊದಲ", "ആദ്യ")) return 1;
        if (has(t, "second", "2nd", "இரண்டாவது", "दूसरा", "दूसरे", "दूसरी", "రెండవ", "ಎರಡನೇ", "രണ്ടാമത്തെ")) return 2;
        if (has(t, "third", "3rd", "மூன்றாவது", "तीसरा", "तीसरे", "तीसरी", "మూడవ", "ಮೂರನೇ", "മൂന്നാമത്തെ")) return 3;
        if (has(t, "fourth", "4th", "நான்காவது", "चौथा")) return 4;
        if (has(t, "fifth", "5th", "ஐந்தாவது", "पांचवां")) return 5;
        return null;
    }

    private static boolean has(String text, String... words) {
        for (String w : words) {
            boolean latin = w.charAt(0) < 128;
            if (latin) {
                if (Pattern.compile("(?<![a-z0-9])" + Pattern.quote(w) + "(?![a-z0-9])").matcher(text).find()) return true;
            } else if (w.length() <= 3) {
                // Very short Indic words must stand alone, e.g. "कल" must not match inside "निकल".
                if (Pattern.compile("(?<![\\p{L}\\p{M}])" + Pattern.quote(w) + "(?![\\p{L}\\p{M}])").matcher(text).find()) return true;
            } else if (text.contains(w)) {
                return true;
            }
        }
        return false;
    }
}
