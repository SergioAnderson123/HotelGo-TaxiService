package com.hotelgo.taxiservice.fotos;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Solo se guardan fotos de nuestro bucket (o, en la transicion, base64 / https), nunca otra cosa. */
class FotoUrlPolicyTest {

    private static final String BASE = "https://hotelgo-fotos.s3.us-east-1.amazonaws.com";
    private static final String ID = "0123456789abcdef0123456789abcdef";
    private static final String PROPIA = BASE + "/pub/uid_1-A/" + ID + ".jpg";

    private static FotoUrlPolicy politica(boolean base64, boolean externas) {
        return new FotoUrlPolicy(BASE + "/", base64, externas);
    }

    @Test
    void aceptaUrlsDelPropioBucketYVacios() {
        FotoUrlPolicy p = politica(false, false);
        assertEquals(PROPIA, p.validar(PROPIA, "fotoUrl"));
        assertNull(p.validar(null, "fotoUrl"));
        assertEquals("", p.validar("", "fotoUrl"));
        assertEquals("  ", p.validar("  ", "fotoUrl"));
    }

    @Test
    void rechazaRutasDelBucketQueNoSonFotosPublicadas() {
        FotoUrlPolicy p = politica(true, true);
        for (String malo : new String[]{
                BASE + "/raw/uid/" + ID + ".jpg",            // el original sin procesar
                BASE + "/pub/../secreto.jpg",
                BASE + "/pub/uid/no-es-id.jpg",
                BASE + "/pub/uid/" + ID + ".html",
                BASE + "/pub/uid/" + ID + ".jpg?x=1",
        }) {
            // las que empiezan con https:// pasan como "externas" solo si se permiten; aqui se prueba con externas=false
            assertThrows(IllegalArgumentException.class, () -> politica(true, false).validar(malo, "fotoUrl"), malo);
        }
        assertFalse(p.esPropia(BASE + "/raw/uid/" + ID + ".jpg"));
    }

    @Test
    void rechazaEsquemasPeligrososYRutasRelativas() {
        FotoUrlPolicy p = politica(true, true);
        for (String malo : new String[]{"javascript:alert(1)", "http://sitio.com/a.jpg", "/etc/passwd", "foto.jpg",
                "file:///c:/x.jpg", "data:text/html;base64,PGgxPg=="}) {
            assertThrows(IllegalArgumentException.class, () -> p.validar(malo, "fotoUrl"), malo);
        }
    }

    @Test
    void base64SoloMientrasLaTransicionLoPermita() {
        String b64 = "data:image/jpeg;base64,/9j/4AAQ";
        assertEquals(b64, politica(true, false).validar(b64, "fotoUrl"));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> politica(false, false).validar(b64, "fotoUrl"));
        assertTrue(e.getMessage().contains("presign"));
    }

    @Test
    void base64GigantesSeRechazan() {
        String enorme = "data:image/jpeg;base64," + "A".repeat(3_000_001);
        assertThrows(IllegalArgumentException.class, () -> politica(true, true).validar(enorme, "fotoUrl"));
    }

    @Test
    void urlsHttpsExternasSegunConfiguracion() {
        assertEquals("https://otro.com/a.jpg", politica(false, true).validar("https://otro.com/a.jpg", "fotoUrl"));
        assertThrows(IllegalArgumentException.class, () -> politica(false, false).validar("https://otro.com/a.jpg", "fotoUrl"));
    }

    @Test
    void sinBaseConfiguradaNingunaUrlEsPropia() {
        FotoUrlPolicy p = new FotoUrlPolicy("", true, false);
        assertFalse(p.esPropia(PROPIA));
    }

    @Test
    void miniaturaSoloParaFotosPropias() {
        FotoUrlPolicy p = politica(true, true);
        assertEquals(BASE + "/pub/uid_1-A/" + ID + "_thumb.jpg", p.miniatura(PROPIA));
        assertEquals("https://otro.com/a.jpg", p.miniatura("https://otro.com/a.jpg"));
        assertNull(p.miniatura(null));
    }
}
