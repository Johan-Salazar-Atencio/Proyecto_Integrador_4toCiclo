"""Regenera con la IA los cuidados de las especies que ya estan en el catalogo.

Spring solo guarda cuidados la primera vez que ve una especie, asi que al cambiar el prompt (por ejemplo, el formato
de las tarjetas de la ficha) las especies antiguas se quedan con los textos viejos. Este comando los rehace.

- Solo reemplaza las secciones generadas por la IA (generado_por_ia = true). Las que el admin edito a mano se
  conservan, y su tipo no se vuelve a generar.
- No toca nada mas de la especie (nombre, apariencia en datos_ia_raw, frecuencias...).
- Omite las especies genericas ("Plantae sp.", "Plantae indet."...) y las despublicadas.
- Cada especie va en su propia transaccion: si la IA falla con una, las demas siguen.

Uso:
    python manage.py regenerar_cuidados --simular          # muestra lo que haria, sin escribir
    python manage.py regenerar_cuidados                    # todas las especies publicadas
    python manage.py regenerar_cuidados --ids 1 2 16       # solo esas
"""
from django.core.management.base import BaseCommand
from django.db import transaction

from catalog.models import CuidadoSeccion, PlantaCatalogo
from ia_engine.providers.factory import get_provider


def es_generica(cientifico: str) -> bool:
    nombre = (cientifico or "").strip().lower()
    return not nombre or nombre.startswith("plantae")


class Command(BaseCommand):
    help = "Rehace con la IA los cuidados (generados por IA) de las especies del catalogo."

    def add_arguments(self, parser):
        parser.add_argument("--ids", nargs="*", type=int, help="id_catalogo a regenerar (por defecto, todas)")
        parser.add_argument("--simular", action="store_true", help="No escribe: solo muestra lo que haria")
        parser.add_argument("--provider", default=None, help="openai|gemini|local|mock|auto")

    def handle(self, *args, **options):
        especies = PlantaCatalogo.objects.filter(publicada=True).order_by("id_catalogo")
        if options["ids"]:
            especies = especies.filter(id_catalogo__in=options["ids"])
        provider = get_provider(options["provider"])
        simular = options["simular"]
        self.stdout.write(self.style.NOTICE(f"Proveedor de IA: {provider.name}{' (simulacion)' if simular else ''}"))

        hechas = omitidas = fallidas = 0
        for especie in especies:
            etiqueta = f"#{especie.id_catalogo} {especie.nombre_comun} ({especie.nombre_cientifico})"
            if es_generica(especie.nombre_cientifico):
                self.stdout.write(f"  - {etiqueta}: especie generica, se omite")
                omitidas += 1
                continue
            try:
                resultado = provider.cuidados_de(especie.nombre_comun, especie.nombre_cientifico)
            except Exception as exc:  # noqa: BLE001  una especie fallida no detiene el resto
                self.stdout.write(self.style.ERROR(f"  x {etiqueta}: la IA fallo ({exc})"))
                fallidas += 1
                continue

            manuales = CuidadoSeccion.objects.filter(id_catalogo=especie, generado_por_ia=False)
            tipos_manuales = set(manuales.values_list("tipo", flat=True))
            nuevas = [c for c in resultado.get("cuidados") or [] if c["tipo"] not in tipos_manuales]
            if not nuevas:
                self.stdout.write(self.style.WARNING(f"  ! {etiqueta}: la IA no devolvio cuidados, se deja como estaba"))
                fallidas += 1
                continue

            resumen = ", ".join(f"{c['tipo']}: {c['titulo']}" for c in nuevas)
            if simular:
                self.stdout.write(f"  ~ {etiqueta}: {resumen}")
                hechas += 1
                continue

            with transaction.atomic():
                CuidadoSeccion.objects.filter(id_catalogo=especie, generado_por_ia=True).delete()
                inicio = manuales.count()
                CuidadoSeccion.objects.bulk_create([
                    CuidadoSeccion(
                        id_catalogo=especie,
                        tipo=c["tipo"],
                        titulo=c["titulo"][:100],
                        contenido=c["contenido"],
                        orden=inicio + i,
                        generado_por_ia=True,
                    )
                    for i, c in enumerate(nuevas)
                ])
            self.stdout.write(self.style.SUCCESS(f"  ok {etiqueta}: {resumen}"))
            hechas += 1

        self.stdout.write(self.style.SUCCESS(f"Listo: {hechas} regeneradas, {omitidas} omitidas, {fallidas} con error."))
