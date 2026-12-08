package com.pm.urlshortner.util;

//Just like decimal uses 10 digits (0-9), Base62 uses 62 characters (0-9, a-z, A-Z)
// to turn a big number into a tiny URL-safe string (for example, 100000 becomes q0U).

public class Base62Encoder {

    private static final String ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private static final int BASE = ALPHABET.length();

    private Base62Encoder() {}

    public static String encode(long num) {
        if(num ==0) {
            return "0";
        }
        StringBuilder sb = new StringBuilder();
        while (num > 0) {
            sb.append(ALPHABET.charAt((int) (num % BASE)));
            num /= BASE;
        }
        return sb.reverse().toString();
    }

}
