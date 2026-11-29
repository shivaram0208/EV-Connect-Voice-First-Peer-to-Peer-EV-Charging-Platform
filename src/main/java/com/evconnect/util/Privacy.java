package com.evconnect.util;

import java.util.regex.Pattern;

public final class Privacy {
    private static final Pattern PHONE = Pattern.compile("(?<![\\d.])(?:\\+?91[\\s-]?)?[6-9](?:[\\s-]?\\d){9}(?![\\d.])");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.-]+");

    private Privacy() {}

    /** Hides Indian mobile numbers and e-mail addresses typed into chat. */
    public static String mask(String text) {
        return EMAIL.matcher(PHONE.matcher(text).replaceAll("[number hidden]")).replaceAll("[email hidden]");
    }
}
