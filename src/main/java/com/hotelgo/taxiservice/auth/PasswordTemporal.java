package com.hotelgo.taxiservice.auth;

import java.security.SecureRandom;

/** Genera contraseñas temporales legibles (sin caracteres que se confundan: 0/O, 1/l/I). */
public final class PasswordTemporal {

    private static final String LETRAS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz";
    private static final String NUMEROS = "23456789";
    private static final String TODOS = LETRAS + NUMEROS;
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordTemporal() {
    }

    /** 10 caracteres con al menos una letra mayúscula, una minúscula y un número. */
    public static String generar() {
        char[] c = new char[10];
        c[0] = LETRAS.charAt(RANDOM.nextInt(24));                 // mayúscula
        c[1] = LETRAS.charAt(24 + RANDOM.nextInt(23));            // minúscula
        c[2] = NUMEROS.charAt(RANDOM.nextInt(NUMEROS.length()));  // número
        for (int i = 3; i < c.length; i++) {
            c[i] = TODOS.charAt(RANDOM.nextInt(TODOS.length()));
        }
        for (int i = c.length - 1; i > 0; i--) {                  // mezclar
            int j = RANDOM.nextInt(i + 1);
            char t = c[i];
            c[i] = c[j];
            c[j] = t;
        }
        return new String(c);
    }
}
