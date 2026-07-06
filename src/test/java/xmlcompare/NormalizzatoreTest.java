package xmlcompare;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class NormalizzatoreTest {

    @Test
    void numeri() {
        assertEquals(Normalizzatore.normalizza("1.234,50"), Normalizzatore.normalizza("1234.50"));
        assertEquals(Normalizzatore.normalizza("1,234,567.89"), Normalizzatore.normalizza("1234567,89"));
        assertEquals(Normalizzatore.normalizza("7,00"), Normalizzatore.normalizza("7"));
        assertNotEquals(Normalizzatore.normalizza("7,01"), Normalizzatore.normalizza("7.00"));
    }

    @Test
    void date() {
        assertEquals(Normalizzatore.normalizza("01/03/2026"), Normalizzatore.normalizza("2026-03-01"));
        assertEquals(Normalizzatore.normalizza("15.03.2026"), Normalizzatore.normalizza("20260315"));
        assertNotEquals(Normalizzatore.normalizza("02/03/2026"), Normalizzatore.normalizza("2026-03-01"));
    }

    @Test
    void dataConOra() {
        assertEquals(Normalizzatore.normalizza("2026-03-01T10:30:00"),
                Normalizzatore.normalizza("01/03/2026 10:30:00"));
    }

    @Test
    void booleaniESpazi() {
        assertEquals(Normalizzatore.normalizza("si"), Normalizzatore.normalizza("TRUE"));
        assertEquals(Normalizzatore.normalizza("  a  b "), Normalizzatore.normalizza("a b"));
    }

    @Test
    void dataInvalidaTrattataComeNumero() {
        // 20261301 non e' una data valida (mese 13): resta un numero
        assertEquals("num:20261301", Normalizzatore.normalizza("20261301"));
    }
}
