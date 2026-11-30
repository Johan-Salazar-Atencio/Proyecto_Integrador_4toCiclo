-- V37: los abonos de la tienda pasan a llamarse "fertilizantes" (el reforzado revive plantas muertas) y el cuidado
-- "Abonar" tiene un tope diario por planta. Aditiva: no borra datos. Los codigos internos (ABONO_*) no cambian.

-- Veces al dia que se puede usar "Abonar" en una planta (lo ajusta el admin en Economia del juego)
INSERT INTO parametros_juego (clave, valor, descripcion)
VALUES ('ABONOS_POR_DIA', 3, 'Veces al dia que se puede usar el cuidado Abonar en una misma planta')
ON CONFLICT (clave) DO NOTHING;

-- Contador del cupo diario de "Abonar"
ALTER TABLE plantas_usuario ADD COLUMN abonos_hoy INT NOT NULL DEFAULT 0;
ALTER TABLE plantas_usuario ADD COLUMN dia_abonos DATE;

-- Nombres y descripciones de la tienda. Solo si siguen con el texto de fabrica: no se pisa lo que edito el admin.
UPDATE items_tienda SET nombre = 'Fertilizante suave',
       descripcion = 'Suma medio dia de crecimiento. Dos fertilizantes suaves hacen 1 dia.'
WHERE codigo = 'ABONO_MEDIO' AND nombre = 'Abono suave';

UPDATE items_tienda SET nombre = 'Fertilizante orgánico',
       descripcion = 'Suma 1 día de crecimiento a tu planta (máximo un fertilizante al día por planta).'
WHERE codigo = 'ABONO_1' AND nombre = 'Abono orgánico';

UPDATE items_tienda SET nombre = 'Fertilizante reforzado',
       descripcion = 'Suma 3 días de crecimiento de golpe y revive una planta muerta. El más caro y el que más rinde.'
WHERE codigo = 'ABONO_3' AND nombre = 'Abono reforzado';
