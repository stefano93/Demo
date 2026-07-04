import unittest

from xmlcompare.pairing import abbina_coppie, estrai_valore_da_path

XML_V1 = b"<Ordine><Testata><IdOrdine>ORD-1</IdOrdine></Testata></Ordine>"
XML_V2 = b"<Ordine><Testata><IdOrdine>ORD-2</IdOrdine></Testata></Ordine>"
XML_N1 = b"<Ordine><Testata><IdOrdine>ORD-1</IdOrdine></Testata></Ordine>"
XML_N2 = b"<Ordine><Testata><IdOrdine>ORD-2</IdOrdine></Testata></Ordine>"


class TestEstraiValore(unittest.TestCase):
    def test_path_con_radice(self):
        self.assertEqual(
            estrai_valore_da_path(XML_V1, "/Ordine/Testata/IdOrdine"), "ORD-1")

    def test_path_senza_radice(self):
        self.assertEqual(
            estrai_valore_da_path(XML_V1, "Testata/IdOrdine"), "ORD-1")

    def test_attributo(self):
        xml = b"<Doc id='ABC'><X/></Doc>"
        self.assertEqual(estrai_valore_da_path(xml, "/Doc/@id"), "ABC")

    def test_indice(self):
        xml = b"<r><k>a</k><k>b</k></r>"
        self.assertEqual(estrai_valore_da_path(xml, "/r/k[2]"), "b")

    def test_path_inesistente(self):
        self.assertIsNone(estrai_valore_da_path(XML_V1, "/Ordine/Niente"))


class TestAbbinamento(unittest.TestCase):
    def test_csv_per_nome(self):
        csv = b"file_vecchio;file_nuovo\nv1.xml;n1.xml\nv2.xml;n2.xml\n"
        esito = abbina_coppie({"v1.xml": XML_V1, "v2.xml": XML_V2},
                              {"n1.xml": XML_N1, "n2.xml": XML_N2}, csv)
        self.assertEqual([(c.nome_vecchio, c.nome_nuovo) for c in esito.coppie],
                         [("v1.xml", "n1.xml"), ("v2.xml", "n2.xml")])
        self.assertEqual(esito.avvisi, [])

    def test_csv_per_nome_file_mancante(self):
        csv = b"file_vecchio,file_nuovo\nv1.xml,manca.xml\n"
        esito = abbina_coppie({"v1.xml": XML_V1}, {"n1.xml": XML_N1}, csv)
        self.assertEqual(esito.coppie, [])
        self.assertEqual(len(esito.avvisi), 1)

    def test_csv_per_id_con_path_nel_csv(self):
        csv = (b"id;id_path\n"
               b"ORD-1;/Ordine/Testata/IdOrdine\n"
               b"ORD-2;/Ordine/Testata/IdOrdine\n")
        esito = abbina_coppie({"a.xml": XML_V1, "b.xml": XML_V2},
                              {"c.xml": XML_N2, "d.xml": XML_N1}, csv)
        coppie = {c.id_coppia: (c.nome_vecchio, c.nome_nuovo) for c in esito.coppie}
        self.assertEqual(coppie["ORD-1"], ("a.xml", "d.xml"))
        self.assertEqual(coppie["ORD-2"], ("b.xml", "c.xml"))

    def test_csv_per_id_con_path_dal_form(self):
        csv = b"id\nORD-1\n"
        esito = abbina_coppie({"a.xml": XML_V1}, {"d.xml": XML_N1}, csv,
                              id_path="/Ordine/Testata/IdOrdine")
        self.assertEqual(len(esito.coppie), 1)
        self.assertEqual(esito.coppie[0].id_coppia, "ORD-1")

    def test_csv_per_id_senza_path(self):
        csv = b"id\nORD-1\n"
        esito = abbina_coppie({"a.xml": XML_V1}, {"d.xml": XML_N1}, csv)
        self.assertEqual(esito.coppie, [])
        self.assertTrue(any("path" in a for a in esito.avvisi))

    def test_senza_csv_con_id_path(self):
        esito = abbina_coppie({"a.xml": XML_V1, "b.xml": XML_V2},
                              {"c.xml": XML_N2, "d.xml": XML_N1},
                              id_path="/Ordine/Testata/IdOrdine")
        coppie = {c.id_coppia: (c.nome_vecchio, c.nome_nuovo) for c in esito.coppie}
        self.assertEqual(coppie["ORD-1"], ("a.xml", "d.xml"))
        self.assertEqual(coppie["ORD-2"], ("b.xml", "c.xml"))

    def test_senza_csv_per_nome_uguale(self):
        esito = abbina_coppie({"x.xml": XML_V1, "solo_v.xml": XML_V2},
                              {"x.xml": XML_N1})
        self.assertEqual(len(esito.coppie), 1)
        self.assertEqual(esito.coppie[0].nome_vecchio, "x.xml")
        self.assertEqual(len(esito.avvisi), 1)

    def test_id_duplicato(self):
        esito = abbina_coppie({"a.xml": XML_V1, "b.xml": XML_V1},
                              {"c.xml": XML_N1},
                              id_path="/Ordine/Testata/IdOrdine")
        self.assertEqual(len(esito.coppie), 1)
        self.assertTrue(any("duplicato" in a for a in esito.avvisi))


if __name__ == "__main__":
    unittest.main()
