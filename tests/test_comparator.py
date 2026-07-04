import unittest

from xmlcompare.comparator import (
    appiattisci_xml, confronta_campi, confronta_file, normalizza,
)


def _per_categoria(discrepanze):
    gruppi = {}
    for d in discrepanze:
        gruppi.setdefault(d.categoria, []).append(d)
    return gruppi


class TestNormalizza(unittest.TestCase):
    def test_numeri(self):
        self.assertEqual(normalizza("1.234,50"), normalizza("1234.50"))
        self.assertEqual(normalizza("1,234,567.89"), normalizza("1234567,89"))
        self.assertEqual(normalizza("7,00"), normalizza("7"))
        self.assertNotEqual(normalizza("7,01"), normalizza("7.00"))

    def test_date(self):
        self.assertEqual(normalizza("01/03/2026"), normalizza("2026-03-01"))
        self.assertEqual(normalizza("15.03.2026"), normalizza("20260315"))
        self.assertNotEqual(normalizza("02/03/2026"), normalizza("2026-03-01"))

    def test_booleani_e_spazi(self):
        self.assertEqual(normalizza("si"), normalizza("TRUE"))
        self.assertEqual(normalizza("  a  b "), normalizza("a b"))


class TestAppiattisci(unittest.TestCase):
    def test_path_indici_e_attributi(self):
        campi = appiattisci_xml(
            "<r><a x='1'>v</a><b>1</b><b>2</b></r>")
        paths = {c.path: c.valore for c in campi}
        self.assertEqual(paths["/r/a"], "v")
        self.assertEqual(paths["/r/a/@x"], "1")
        self.assertEqual(paths["/r/b[1]"], "1")
        self.assertEqual(paths["/r/b[2]"], "2")

    def test_namespace_rimossi(self):
        campi = appiattisci_xml(
            "<ns:r xmlns:ns='http://x'><ns:a>v</ns:a></ns:r>")
        self.assertEqual(campi[0].path, "/r/a")


class TestConfronto(unittest.TestCase):
    def test_uguale_formato_valore(self):
        v = appiattisci_xml("<r><d>01/03/2026</d><p>1.234,50</p><q>2</q><n>x</n></r>")
        n = appiattisci_xml("<r><d>2026-03-01</d><p>1234.50</p><q>3</q><n>x</n></r>")
        gruppi = _per_categoria(confronta_campi(v, n))
        self.assertEqual(len(gruppi["formato"]), 2)
        self.assertEqual(len(gruppi["valore"]), 1)
        self.assertEqual(len(gruppi["uguale"]), 1)

    def test_path_spostato(self):
        v = appiattisci_xml("<r><a><Codice>CL-778</Codice></a></r>")
        n = appiattisci_xml("<r><b><Codice>CL-778</Codice></b></r>")
        gruppi = _per_categoria(confronta_campi(v, n))
        self.assertEqual(len(gruppi["spostato"]), 1)
        d = gruppi["spostato"][0]
        self.assertEqual(d.path_vecchio, "/r/a/Codice")
        self.assertEqual(d.path_nuovo, "/r/b/Codice")

    def test_path_spostato_e_rinominato(self):
        v = appiattisci_xml("<r><Cliente><Codice>CL-778</Codice></Cliente></r>")
        n = appiattisci_xml("<r><Testata><CodiceCliente>CL-778</CodiceCliente></Testata></r>")
        gruppi = _per_categoria(confronta_campi(v, n))
        self.assertEqual(len(gruppi["spostato"]), 1)
        self.assertIn("rinominato", gruppi["spostato"][0].nota)

    def test_solo_vecchio_solo_nuovo(self):
        v = appiattisci_xml("<r><a>x</a><vecchio>1z9</vecchio></r>")
        n = appiattisci_xml("<r><a>x</a><nuovo>2k7</nuovo></r>")
        gruppi = _per_categoria(confronta_campi(v, n))
        self.assertEqual(len(gruppi["solo_vecchio"]), 1)
        self.assertEqual(len(gruppi["solo_nuovo"]), 1)

    def test_valori_generici_non_abbinati_per_solo_valore(self):
        # "0" e' troppo generico per dedurre uno spostamento senza nome tag
        v = appiattisci_xml("<r><a>0</a></r>")
        n = appiattisci_xml("<r><b>0</b></r>")
        gruppi = _per_categoria(confronta_campi(v, n))
        self.assertNotIn("spostato", gruppi)
        self.assertEqual(len(gruppi["solo_vecchio"]), 1)
        self.assertEqual(len(gruppi["solo_nuovo"]), 1)

    def test_xml_non_valido(self):
        r = confronta_file("X", "v.xml", b"<r>", "n.xml", b"<r/>")
        self.assertEqual(r.esito, "ERRORE")
        self.assertIn("v.xml", r.errore)

    def test_esito_ok(self):
        r = confronta_file("X", "v.xml", b"<r><a>1</a></r>", "n.xml", b"<r><a>1</a></r>")
        self.assertEqual(r.esito, "OK")


if __name__ == "__main__":
    unittest.main()
