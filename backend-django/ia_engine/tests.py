"""Pruebas del motor de IA. No requieren base de datos (SimpleTestCase)."""
from django.test import SimpleTestCase, override_settings

from ia_engine.providers import base
from ia_engine.providers.factory import get_provider
from ia_engine.providers.mock_provider import MockProvider

# apariencia: rasgos visuales para el jardin pixel art (None si la IA no los da)
CONTRATO_IDENT = {"nombreComun", "nombreCientifico", "confianza", "cuidados", "datosRaw", "apariencia"}


class PromptTests(SimpleTestCase):
    def test_prompt_cuidados_conserva_llaves_json(self):
        prompt = base.prompt_cuidados("Monstera", "Monstera deliciosa")
        self.assertIn("Monstera deliciosa", prompt)
        self.assertIn('"cuidados"', prompt)

    def test_prompt_con_nombre_vacio(self):
        self.assertTrue(base.prompt_cuidados(""))


class PromptTarjetasTests(SimpleTestCase):
    """El prompt pide el formato de las tarjetas de la ficha (titulo corto, frases-paso, dato rapido)."""

    def test_los_dos_prompts_llevan_las_reglas_de_las_tarjetas(self):
        for prompt in (base.PROMPT_IDENTIFICAR, base.prompt_cuidados("Rosa", "Rosa sp.")):
            self.assertIn(base.REGLAS_CUIDADOS, prompt)
            for tipo in ("RIEGO", "LUZ", "TEMPERATURA", "SUSTRATO", "ABONO"):
                self.assertIn(tipo, prompt)


class CuidadosTarjetasTests(SimpleTestCase):
    def cuidados(self, items):
        return base.normalizar_identificacion({"nombre_comun": "X", "cuidados": items}, "{}")["cuidados"]

    def test_ordena_como_la_ficha_y_deja_uno_por_tipo(self):
        r = self.cuidados([
            {"tipo": "ABONO", "titulo": "Abono", "contenido": "Cada 15 dias."},
            {"tipo": "RIEGO", "titulo": "Riego moderado", "contenido": "Cada 7 dias."},
            {"tipo": "RIEGO", "titulo": "Otro riego", "contenido": "Repetido."},
            {"tipo": "LUZ", "titulo": "Luz indirecta", "contenido": "De 6 a 8 horas."},
        ])
        self.assertEqual([c["tipo"] for c in r], ["RIEGO", "LUZ", "ABONO"])
        self.assertEqual(r[0]["titulo"], "Riego moderado")

    def test_titulo_corto_sin_punto(self):
        r = self.cuidados([{"tipo": "LUZ", "titulo": "luz brillante pero indirecta durante gran parte del dia.", "contenido": "x"}])
        self.assertLessEqual(len(r[0]["titulo"]), 40)
        self.assertFalse(r[0]["titulo"].endswith("."))
        self.assertTrue(r[0]["titulo"][0].isupper())

    def test_contenido_en_frases_completas_y_sin_markdown(self):
        r = self.cuidados([{"tipo": "RIEGO", "titulo": "t", "contenido": "**Riega** cada 7 dias. Evita encharcar. Usa agua reposada. Vacia el plato. Revisa el drenaje"}])
        self.assertEqual(r[0]["contenido"], "Riega cada 7 dias. Evita encharcar. Usa agua reposada. Vacia el plato.")

    def test_toxicidad_y_plagas_que_no_aplican_se_quitan(self):
        r = self.cuidados([
            {"tipo": "TOXICIDAD", "titulo": "No toxica", "contenido": "No es toxica para mascotas ni personas."},
            {"tipo": "PLAGAS", "titulo": "Sana", "contenido": "No se observan plagas en la foto."},
            {"tipo": "TOXICIDAD", "titulo": "Toxica para gatos", "contenido": "Es toxica para gatos y perros: causa vomitos."},
        ])
        self.assertEqual([c["tipo"] for c in r], ["TOXICIDAD"])
        self.assertIn("gatos", r[0]["contenido"])


class ParseJsonTests(SimpleTestCase):
    def test_con_fences(self):
        texto = '```json\n{"a": 1}\n```'
        self.assertEqual(base.parse_json(texto), {"a": 1})

    def test_json_plano(self):
        self.assertEqual(base.parse_json('{"b": 2}'), {"b": 2})


class NormalizacionTests(SimpleTestCase):
    def test_identificacion_contrato(self):
        r = base.normalizar_identificacion(
            {"nombre_comun": "X", "confianza": 90,
             "cuidados": [{"tipo": "riego", "titulo": "t", "contenido": "c"}]},
            "{}",
        )
        self.assertEqual(set(r.keys()), CONTRATO_IDENT)
        self.assertEqual(r["cuidados"][0]["tipo"], "RIEGO")

    def test_tipo_invalido_es_otro(self):
        r = base.normalizar_identificacion(
            {"nombre_comun": "X", "cuidados": [{"tipo": "xyz", "titulo": "t", "contenido": "c"}]},
            "{}",
        )
        self.assertEqual(r["cuidados"][0]["tipo"], "OTRO")

    def test_cuidado_sin_contenido_se_descarta(self):
        r = base.normalizar_identificacion(
            {"nombre_comun": "X", "cuidados": [{"tipo": "RIEGO", "titulo": "t", "contenido": ""}]},
            "{}",
        )
        self.assertEqual(r["cuidados"], [])

    def test_cuidados_metadatos(self):
        r = base.normalizar_cuidados(
            {"nombre_comun": "Y", "es_toxica_mascotas": True,
             "frecuencia_riego_dias": 5, "frecuencia_sol_horas": 6, "cuidados": []},
            "{}",
        )
        self.assertTrue(r["esToxicaMascotas"])
        self.assertEqual(r["frecuenciaRiegoDias"], 5)
        self.assertEqual(r["frecuenciaSolHoras"], 6)


class EspeciePixelTests(SimpleTestCase):
    """Las 16 especies con dibujo propio en el jardin se reconocen por el nombre cientifico o el comun."""

    def test_reconoce_por_nombre_cientifico_con_variantes(self):
        casos = {
            "Cantua buxifolia": "cantuta", "Cinchona officinalis": "quina", "Puya raimondii": "puya",
            "Masdevallia veitchiana": "wakanki", "Prosopis pallida": "huarango", "Jarava ichu": "ichu",
            "Stipa ichu": "ichu", "Polylepis racemosa": "quenua", "Pouteria lucuma": "lucuma",
            "Physalis peruviana": "aguaymanto", "Chenopodium quinoa": "quinua", "Phyllanthus niruri": "chancapiedra",
            "Piper aduncum": "matico", "Schinus molle": "molle", "Dracaena trifasciata": "lengua_suegra",
            "Sansevieria trifasciata": "lengua_suegra", "Aloe vera": "sabila", "Aloe barbadensis Miller": "sabila",
            "Nephrolepis exaltata": "helecho_espada",
        }
        for cientifico, especie in casos.items():
            self.assertEqual(base.especie_pixel(cientifico)[0], especie, cientifico)

    def test_reconoce_por_nombre_comun_si_el_cientifico_no_coincide(self):
        self.assertEqual(base.especie_pixel("Especie no identificada", "Sábila"), ("sabila", "roseta"))
        self.assertEqual(base.especie_pixel("", "Queñua"), ("quenua", "arbol"))

    def test_no_confunde_otras_plantas(self):
        for cientifico, comun in [("Piper nigrum", "Pimienta"), ("Capsicum annuum", "Pimiento"), ("Aloe arborescens", "Aloe"),
                                  ("Dracaena marginata", "Dracena"), ("Puyaxx", ""), ("Monstera deliciosa", "Costilla de Adán")]:
            self.assertIsNone(base.especie_pixel(cientifico, comun), cientifico)

    def test_la_apariencia_lleva_la_especie_y_su_forma(self):
        r = base.normalizar_identificacion(
            {"nombre_comun": "Lúcuma", "nombre_cientifico": "Pouteria lucuma",
             "apariencia": {"forma": "arbusto", "color_hoja": "#336633", "tiene_fruto": True, "color_fruto": "#88aa33"}},
            "{}",
        )
        self.assertEqual(r["apariencia"]["especie"], "lucuma")
        self.assertEqual(r["apariencia"]["forma"], "arbol")
        self.assertEqual(r["apariencia"]["colorHoja"], "#336633")

    def test_sin_apariencia_de_la_ia_igual_dibuja_la_especie(self):
        r = base.normalizar_identificacion({"nombre_comun": "Molle", "nombre_cientifico": "Schinus molle"}, "{}")
        self.assertEqual(r["apariencia"]["especie"], "molle")

    def test_otras_plantas_no_cambian(self):
        r = base.normalizar_identificacion(
            {"nombre_cientifico": "Rosa sp.", "apariencia": {"forma": "arbusto", "color_hoja": "#336633"}}, "{}"
        )
        self.assertNotIn("especie", r["apariencia"])
        self.assertIsNone(base.normalizar_identificacion({"nombre_cientifico": "Rosa sp."}, "{}")["apariencia"])


class MockProviderTests(SimpleTestCase):
    def test_identificar(self):
        r = MockProvider().identificar(b"bytes", "foto.jpg")
        self.assertEqual(r["nombreComun"], "Monstera")
        self.assertGreaterEqual(len(r["cuidados"]), 3)

    def test_cuidados_de(self):
        r = MockProvider().cuidados_de("Pothos", "Epipremnum aureum")
        self.assertEqual(r["nombreCientifico"], "Epipremnum aureum")
        self.assertIn("esToxicaMascotas", r)


class FactoryTests(SimpleTestCase):
    def test_proveedor_explicito_mock(self):
        self.assertEqual(get_provider("mock").name, "mock")

    def test_proveedor_desconocido(self):
        with self.assertRaises(ValueError):
            get_provider("inexistente")


class CadenaRespaldoTests(SimpleTestCase):
    """La cadena permite que la IA local caida se atienda con Gemini."""

    def setUp(self):
        from ia_engine.providers import factory

        self.factory = factory
        self._caidos = dict(factory._caidos)
        factory._caidos.clear()

    def tearDown(self):
        self.factory._caidos.clear()
        self.factory._caidos.update(self._caidos)

    def test_cadena_auto_prioriza_webui_sobre_gemini(self):
        with self.settings(IA_PROVIDER="auto", WEBUI_API_KEY="k", WEBUI_BASE_URL="http://webui.test", GEMINI_API_KEY="k", OPENAI_API_KEY=""):
            cadena = [p.name for p in self.factory.get_provider_chain("auto")]
        self.assertEqual(cadena[:2], ["webui", "gemini"])

    def test_auto_del_pedido_no_pisa_un_motor_fijo_del_servidor(self):
        """QA-15: Spring mandaba provider=auto y con IA_PROVIDER=gemini se probaba primero WebUI (15 s)."""
        with self.settings(IA_PROVIDER="gemini", WEBUI_API_KEY="k", WEBUI_BASE_URL="http://webui.test", GEMINI_API_KEY="k",
                           OPENAI_API_KEY=""):
            self.assertEqual(self.factory.get_provider_chain("auto")[0].name, "gemini")
            self.assertEqual(self.factory.get_provider_chain(None)[0].name, "gemini")
            self.assertEqual(self.factory.get_provider_chain("webui")[0].name, "webui")

    def test_cadena_explicita_agrega_respaldo(self):
        with self.settings(WEBUI_API_KEY="k", WEBUI_BASE_URL="http://webui.test", GEMINI_API_KEY="k", OPENAI_API_KEY=""):
            cadena = [p.name for p in self.factory.get_provider_chain("webui")]
        self.assertEqual(cadena[0], "webui")
        self.assertIn("gemini", cadena)

    def test_cadena_sin_motores_no_inventa_con_mock(self):
        """QA-09: sin motores reales no se usa mock por defecto (inventaba siempre una Monstera)."""
        with self.settings(IA_PROVIDER="auto", WEBUI_API_KEY="", GEMINI_API_KEY="", OPENAI_API_KEY=""):
            self.assertEqual(self.factory.get_provider_chain("auto"), [])
            self.assertEqual(self.factory.get_provider_chain(None), [])
            with self.assertRaises(ValueError):
                self.factory.get_provider("auto")

    def test_mock_solo_si_se_pide(self):
        with self.settings(IA_PROVIDER="mock", WEBUI_API_KEY="", GEMINI_API_KEY="", OPENAI_API_KEY=""):
            self.assertEqual([p.name for p in self.factory.get_provider_chain(None)], ["mock"])
        with self.settings(IA_PROVIDER="auto", WEBUI_API_KEY="", GEMINI_API_KEY="", OPENAI_API_KEY=""):
            self.assertEqual([p.name for p in self.factory.get_provider_chain("mock")], ["mock"])

    def test_motor_caido_se_salta_durante_el_cooldown(self):
        with self.settings(IA_PROVIDER="auto", WEBUI_API_KEY="k", WEBUI_BASE_URL="http://webui.test", GEMINI_API_KEY="k", OPENAI_API_KEY=""):
            self.factory.marcar_caido("webui")
            cadena = [p.name for p in self.factory.get_provider_chain("auto")]
        self.assertNotIn("webui", cadena)
        self.assertEqual(cadena[0], "gemini")

    def test_todos_en_cooldown_no_cae_a_mock(self):
        with self.settings(IA_PROVIDER="auto", WEBUI_API_KEY="k", WEBUI_BASE_URL="http://webui.test", GEMINI_API_KEY="k", OPENAI_API_KEY=""):
            self.factory.marcar_caido("webui")
            self.factory.marcar_caido("gemini")
            cadena = [p.name for p in self.factory.get_provider_chain("auto")]
        self.assertNotIn("mock", cadena)
        self.assertEqual(cadena[:2], ["webui", "gemini"])

    def test_indisponibilidad_detecta_error_de_conexion(self):
        import requests

        self.assertTrue(
            self.factory.es_indisponibilidad(requests.ConnectionError("sin red"))
        )
        self.assertFalse(self.factory.es_indisponibilidad(ValueError("json malo")))


class PermisoMotorIaTests(SimpleTestCase):
    """El motor de IA solo atiende a Spring: con clave, o desde la propia maquina."""

    def _permitido(self, remote_addr, clave_header=None):
        from rest_framework.test import APIRequestFactory

        from .permisos import SoloClienteInterno

        extra = {"REMOTE_ADDR": remote_addr}
        if clave_header is not None:
            extra["HTTP_X_IA_CLAVE"] = clave_header
        request = APIRequestFactory().post("/api/ia/identificar", **extra)
        return SoloClienteInterno().has_permission(request, None)

    @override_settings(IA_CLAVE_INTERNA="")
    def test_sin_clave_solo_desde_la_maquina(self):
        self.assertTrue(self._permitido("127.0.0.1"))
        self.assertFalse(self._permitido("192.168.1.50"))

    @override_settings(IA_CLAVE_INTERNA="secreta")
    def test_con_clave_hay_que_enviarla(self):
        self.assertTrue(self._permitido("192.168.1.50", "secreta"))
        self.assertFalse(self._permitido("192.168.1.50", "otra"))
        self.assertFalse(self._permitido("127.0.0.1"))


class SinMotorDeIaTests(SimpleTestCase):
    """QA-09: sin ningun motor real el escaneo responde un error claro, no una Monstera inventada."""

    @override_settings(IA_PROVIDER="auto", IA_CLAVE_INTERNA="", WEBUI_API_KEY="", GEMINI_API_KEY="", OPENAI_API_KEY="")
    def test_identificar_sin_motor_da_502_con_mensaje(self):
        from django.core.files.uploadedfile import SimpleUploadedFile
        from rest_framework.test import APIRequestFactory

        from .views import IdentificarView

        foto = SimpleUploadedFile("hoja.jpg", b"\xff\xd8\xff bytes", content_type="image/jpeg")
        request = APIRequestFactory().post("/api/ia/identificar", {"imagen": foto}, format="multipart",
                                           REMOTE_ADDR="127.0.0.1")
        respuesta = IdentificarView.as_view()(request)
        self.assertEqual(respuesta.status_code, 502)
        self.assertIn("No hay ningun motor de IA configurado", respuesta.data["error"])
        self.assertNotIn("Monstera", str(respuesta.data))
