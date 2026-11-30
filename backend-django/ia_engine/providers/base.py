"""Contrato comun de proveedores de IA y normalizacion de respuestas.

El formato de salida es la clave de la integracion: Spring Boot consume este
JSON con su `IaResultDto`, cuyos campos son camelCase:
    { nombreComun, nombreCientifico, confianza, cuidados[], datosRaw }

Cada proveedor (OpenAI, Gemini, local, mock) traduce la respuesta cruda del
modelo a este contrato unico.
"""
import json
import re
from abc import ABC, abstractmethod

TIPOS_VALIDOS = {
    "RIEGO",
    "LUZ",
    "SUSTRATO",
    "TEMPERATURA",
    "PODA",
    "PLAGAS",
    "TOXICIDAD",
    "ABONO",
    "OTRO",
}

# Como deben venir los cuidados para las tarjetas de la ficha (web y movil): el titulo va debajo del tipo, el
# contenido se parte en pasos (una frase = un paso) y de la primera frase se saca un "dato rapido" (numero + unidad).
# TOXICIDAD y PLAGAS son el diagnostico: si aparecen, la ficha marca "Toxica" o muestra el aviso.
REGLAS_CUIDADOS = (
    "Reglas para cada cuidado (se muestran como tarjetas en una app movil): "
    "1) 'titulo': de 2 a 4 palabras, en espanol, que digan el consejo y no solo el tipo "
    "(bien: 'Riego moderado', 'Luz brillante indirecta', 'Clima calido', 'Suelo bien drenado'; "
    "mal: 'Riego', 'Luz'). Sin punto final. "
    "2) 'contenido': de 2 a 3 frases cortas (maximo 25 palabras cada una), cada frase una accion "
    "concreta que empiece con mayuscula y termine en punto. "
    "3) La primera frase lleva una cifra con su unidad para leerla de un vistazo: "
    "'cada 7 dias', 'cuando los primeros 2 cm esten secos', '6 a 8 horas de sol', "
    "'entre 18 °C y 30 °C', 'pH 6.0 a 6.8', 'cada 15 dias'. Usa °C, cm, horas, dias o semanas. "
    "4) Un solo cuidado por tipo, en este orden: RIEGO, LUZ, TEMPERATURA, SUSTRATO, ABONO y, si "
    "aplica, PODA. "
    "5) TOXICIDAD solo si la planta es toxica para personas o mascotas (di para quien y que "
    "sintomas); si no lo es, NO incluyas TOXICIDAD. PLAGAS es un diagnostico, no prevencion: "
    "incluyela solo si en la foto se ven danos concretos (manchas, hojas comidas, insectos, moho) y "
    "describe lo que se ve y como tratarlo; si la planta se ve sana, NO incluyas PLAGAS ni consejos "
    "preventivos de plagas. "
    "6) Consejos practicos para un hogar en Peru (interior, balcon o jardin), sin tecnicismos. "
    "7) Todo en espanol neutro, sin emojis ni markdown. "
    "8) Escribe con ortografia correcta: tildes y enie en todos los textos (dias, raices, sequia, "
    "pudricion se escriben 'días', 'raíces', 'sequía', 'pudrición')."
)

PROMPT_IDENTIFICAR = (
    "Eres un botanico experto. Analiza la imagen de la planta y responde SOLO "
    "con un objeto JSON valido, sin texto adicional, con la forma: "
    '{"nombre_comun": "string", "nombre_cientifico": "string", '
    '"confianza": 0-100, "cuidados": [{"tipo": "RIEGO|LUZ|TEMPERATURA|SUSTRATO|'
    'ABONO|PODA|PLAGAS|TOXICIDAD|OTRO", "titulo": "string", '
    '"contenido": "string"}], '
    '"apariencia": {"forma": "arbusto|suculenta|cactus|roseta|monstera|trepadora|'
    'helecho|palmera|arbol", "color_hoja": "#RRGGBB", "tiene_flor": true|false, '
    '"color_flor": "#RRGGBB o null", "tiene_fruto": true|false, '
    '"color_fruto": "#RRGGBB o null"}}. '
    "El nombre_comun es el mas usado en Peru o Latinoamerica. "
    "Incluye siempre RIEGO, LUZ, TEMPERATURA, SUSTRATO y ABONO. "
    + REGLAS_CUIDADOS + " "
    "La apariencia describe a la planta adulta tipica de la especie (no solo la "
    "foto): su forma de crecimiento, el color dominante de sus hojas, y si da "
    "flores o frutos vistosos con su color al madurar."
)

# Formas de crecimiento que entiende el jardin virtual (la web elige el dibujo)
FORMAS = {
    "arbusto", "suculenta", "cactus", "roseta", "monstera",
    "trepadora", "helecho", "palmera", "arbol",
}
_COLOR_HOJA_DEFECTO = "#4f9a52"
_HEX = re.compile(r"#?([0-9a-fA-F]{6})")

PROMPT_CUIDADOS = (
    "Eres un botanico experto. Para la planta '__NOMBRE__' (nombre cientifico "
    "'__CIENTIFICO__') responde SOLO con un objeto JSON valido, sin texto "
    "adicional, con la forma: "
    '{"nombre_comun": "string", "nombre_cientifico": "string", '
    '"es_toxica_mascotas": true|false, "frecuencia_riego_dias": int, '
    '"frecuencia_sol_horas": int, "cuidados": [{"tipo": "RIEGO|LUZ|SUSTRATO|'
    'TEMPERATURA|PODA|PLAGAS|TOXICIDAD|ABONO|OTRO", "titulo": "string", '
    '"contenido": "string"}]}. '
    "Incluye siempre RIEGO, LUZ, TEMPERATURA, SUSTRATO y ABONO. "
    + REGLAS_CUIDADOS
)


def prompt_cuidados(nombre_comun: str, nombre_cientifico: str = "") -> str:
    """Rellena el prompt de cuidados sin romper las llaves literales del JSON."""
    return (
        PROMPT_CUIDADOS
        .replace("__NOMBRE__", nombre_comun or "planta")
        .replace("__CIENTIFICO__", nombre_cientifico or "")
    )


def parse_json(texto):
    """Extrae el primer objeto JSON de un texto del modelo (tolera ```json)."""
    if isinstance(texto, dict):
        return texto
    texto = (texto or "").strip()
    if texto.startswith("```"):
        texto = texto.strip("`")
        if texto.lower().startswith("json"):
            texto = texto[4:]
    inicio = texto.find("{")
    fin = texto.rfind("}")
    if inicio == -1 or fin == -1:
        raise ValueError("La IA no devolvio un JSON valido")
    return json.loads(texto[inicio : fin + 1])


def _datos_raw(raw) -> str:
    """Garantiza que `datosRaw` sea un JSON valido.

    La columna `respuesta_ia_raw` / `datos_ia_raw` es JSONB: si el modelo
    responde con texto antes del JSON ("Aqui tienes: {...}"), insertar la
    respuesta cruda revienta la columna. En ese caso se envuelve el texto
    crudo en un objeto JSON, de modo que nunca se pierde la respuesta.
    """
    if raw is None:
        return "{}"
    if isinstance(raw, (dict, list)):
        return json.dumps(raw, ensure_ascii=False)
    texto = str(raw).strip()
    if not texto:
        return "{}"
    try:
        json.loads(texto)
        return texto
    except (TypeError, ValueError):
        return json.dumps({"respuesta_cruda": texto}, ensure_ascii=False)


# Orden de las tarjetas en la ficha; lo demas va despues
_ORDEN = ["RIEGO", "LUZ", "TEMPERATURA", "SUSTRATO", "ABONO", "PODA", "PLAGAS", "TOXICIDAD", "OTRO"]
_MAX_TITULO = 40
_MAX_FRASES = 4
# El modelo a veces "cumple" el tipo diciendo que no aplica: eso no es diagnostico y marcaria la planta como toxica
_NO_APLICA = re.compile(
    r"^\s*(no\s+(es|resulta|se\s+considera)\s+t[oó]xic|no\s+(presenta|tiene|se\s+(ven|observan|detectan))\s+(plagas|da[nñ]os)"
    r"|no\s+hay\s+(plagas|da[nñ]os)|sin\s+(plagas|toxicidad)|ninguna?|no\s+aplica|n/a)",
    re.IGNORECASE,
)


def _titulo(texto, tipo):
    """Titulo corto de la tarjeta: sin punto final y cortado por palabra si se pasa."""
    titulo = re.sub(r"\s+", " ", str(texto or "")).strip().rstrip(".:;")
    if not titulo:
        return tipo.title()
    if len(titulo) > _MAX_TITULO:
        titulo = titulo[:_MAX_TITULO].rsplit(" ", 1)[0].rstrip(",;:")
    return titulo[0].upper() + titulo[1:]


def _contenido(texto):
    """Frases completas (la tarjeta hace un paso por frase), como mucho _MAX_FRASES, terminadas en punto."""
    texto = re.sub(r"\s+", " ", str(texto or "")).strip()
    texto = re.sub(r"[*_#`]+", "", texto)  # sin markdown
    if not texto:
        return ""
    frases = re.split(r"(?<=[.!?])\s+(?=[A-ZÁÉÍÓÚÑ¿¡])", texto)
    texto = " ".join(frases[:_MAX_FRASES]).strip()
    return texto if texto[-1] in ".!?" else texto + "."


def _normalizar_cuidados(items):
    vistos = set()
    salida = []
    for item in items or []:
        if not isinstance(item, dict):
            continue
        tipo = str(item.get("tipo", "OTRO")).upper()
        if tipo not in TIPOS_VALIDOS:
            tipo = "OTRO"
        contenido = _contenido(item.get("contenido"))
        if not contenido:
            continue
        if tipo in {"TOXICIDAD", "PLAGAS"} and _NO_APLICA.search(contenido):
            continue
        # Una tarjeta por tipo (OTRO puede repetirse)
        if tipo != "OTRO" and tipo in vistos:
            continue
        vistos.add(tipo)
        salida.append({"tipo": tipo, "titulo": _titulo(item.get("titulo"), tipo), "contenido": contenido})
    salida.sort(key=lambda c: _ORDEN.index(c["tipo"]))
    return salida


def _color(valor):
    """'#RRGGBB' en minusculas, o None si el modelo no dio un color valido."""
    coincide = _HEX.fullmatch(str(valor or "").strip())
    return f"#{coincide.group(1).lower()}" if coincide else None


def _booleano(valor) -> bool:
    if isinstance(valor, str):
        return valor.strip().lower() in {"true", "si", "sí", "yes", "1"}
    return bool(valor)


def normalizar_apariencia(data) -> dict | None:
    """Rasgos visuales para dibujar la planta en el jardin virtual.

    Devuelve None si el modelo no los envio (la web usa su dibujo por defecto).
    """
    a = data.get("apariencia")
    if not isinstance(a, dict):
        return None

    def campo(snake, camel):
        return a.get(snake, a.get(camel))

    forma = str(a.get("forma") or "").strip().lower()
    color_flor = _color(campo("color_flor", "colorFlor"))
    color_fruto = _color(campo("color_fruto", "colorFruto"))
    return {
        "forma": forma if forma in FORMAS else "arbusto",
        "colorHoja": _color(campo("color_hoja", "colorHoja")) or _COLOR_HOJA_DEFECTO,
        # Sin color no se puede dibujar la flor/el fruto: se trata como si no tuviera
        "tieneFlor": _booleano(campo("tiene_flor", "tieneFlor")) and color_flor is not None,
        "colorFlor": color_flor,
        "tieneFruto": _booleano(campo("tiene_fruto", "tieneFruto")) and color_fruto is not None,
        "colorFruto": color_fruto,
    }


# Especies con dibujo propio en el jardin (plantaPixelSprites.js / MotorPlanta64.kt). Se reconocen por el
# comienzo del nombre cientifico (genero o genero + especie) o por el nombre comun; la forma es la que
# decide cuanto tarda en crecer (CrecimientoPlanta en Spring) y el dibujo si el cliente no conoce la especie.
ESPECIES_PIXEL = (
    ("cantuta", "arbusto", ("cantua",), ("cantuta", "kantu")),
    ("quina", "arbol", ("cinchona",), ("quina", "cascarilla")),
    ("puya", "roseta", ("puya raimondii", "puya"), ("puya de raimondi", "titanka")),
    ("wakanki", "roseta", ("masdevallia",), ("wakanki", "waqanki")),
    ("huarango", "arbol", ("prosopis",), ("huarango",)),
    ("ichu", "helecho", ("jarava ichu", "stipa ichu", "jarava"), ("ichu",)),
    ("quenua", "arbol", ("polylepis",), ("queñua", "quenua", "queuña")),
    ("lucuma", "arbol", ("pouteria lucuma", "lucuma obovata"), ("lúcuma", "lucuma")),
    ("aguaymanto", "arbusto", ("physalis peruviana",), ("aguaymanto", "uchuva")),
    ("quinua", "arbusto", ("chenopodium quinoa",), ("quinua", "quinoa")),
    ("chancapiedra", "helecho", ("phyllanthus niruri", "phyllanthus"), ("chancapiedra", "chanca piedra")),
    ("matico", "arbusto", ("piper aduncum", "piper angustifolium"), ("matico",)),
    ("molle", "arbol", ("schinus molle", "schinus"), ("molle",)),
    ("lengua_suegra", "suculenta", ("dracaena trifasciata", "sansevieria"), ("lengua de suegra", "sansevieria")),
    ("sabila", "roseta", ("aloe vera", "aloe barbadensis"), ("sábila", "sabila", "aloe vera")),
    ("helecho_espada", "helecho", ("nephrolepis",), ("helecho espada", "helecho de boston", "helecho boston")),
)


def _sin_tildes(texto):
    return (
        str(texto or "").strip().lower()
        .replace("á", "a").replace("é", "e").replace("í", "i").replace("ó", "o").replace("ú", "u")
    )


def especie_pixel(nombre_cientifico, nombre_comun=""):
    """(especie, forma) si la planta tiene dibujo propio en el jardin; si no, None."""
    cientifico = _sin_tildes(nombre_cientifico)
    comun = _sin_tildes(nombre_comun)
    for especie, forma, generos, comunes in ESPECIES_PIXEL:
        if any(cientifico == g or cientifico.startswith(g + " ") for g in generos):
            return especie, forma
    for especie, forma, _generos, comunes in ESPECIES_PIXEL:
        if comun and any(comun == _sin_tildes(c) or comun.startswith(_sin_tildes(c) + " ") for c in comunes):
            return especie, forma
    return None


def _con_especie(apariencia, nombre_cientifico, nombre_comun):
    encontrada = especie_pixel(nombre_cientifico, nombre_comun)
    if not encontrada:
        return apariencia
    especie, forma = encontrada
    base = dict(apariencia) if apariencia else {
        "colorHoja": _COLOR_HOJA_DEFECTO, "tieneFlor": False, "colorFlor": None, "tieneFruto": False, "colorFruto": None,
    }
    base["forma"] = forma
    base["especie"] = especie
    return base


def normalizar_identificacion(data, raw):
    nombre_comun = data.get("nombre_comun") or data.get("nombreComun") or "Planta desconocida"
    nombre_cientifico = data.get("nombre_cientifico") or data.get("nombreCientifico") or "Especie no identificada"
    return {
        "apariencia": _con_especie(normalizar_apariencia(data), nombre_cientifico, nombre_comun),
        "nombreComun": nombre_comun,
        "nombreCientifico": nombre_cientifico,
        "confianza": float(data.get("confianza") or 0),
        "cuidados": _normalizar_cuidados(data.get("cuidados")),
        "datosRaw": _datos_raw(raw),
    }


def normalizar_cuidados(data, raw):
    base = normalizar_identificacion(data, raw)
    base["esToxicaMascotas"] = bool(data.get("es_toxica_mascotas", False))
    base["frecuenciaRiegoDias"] = int(data.get("frecuencia_riego_dias") or 7)
    base["frecuenciaSolHoras"] = int(data.get("frecuencia_sol_horas") or 4)
    return base


class IaProvider(ABC):
    """Interfaz que todo proveedor de IA debe cumplir."""

    name = "base"

    @abstractmethod
    def identificar(self, image_bytes: bytes, filename: str = "scan.jpg") -> dict:
        """Identifica la planta de la foto y devuelve el contrato normalizado."""

    @abstractmethod
    def cuidados_de(self, nombre_comun: str, nombre_cientifico: str = "") -> dict:
        """Genera la ficha de cuidados de una especie sin necesidad de imagen."""
