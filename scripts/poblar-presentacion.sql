-- Datos ficticios para el miércoles 2/12/2026. Solo INSERT; nunca reemplaza datos.
BEGIN;
SELECT set_config('search_path', quote_ident(:'demo_schema'), true);
SELECT set_config('app.demo_fecha', :'demo_fecha', true);
SELECT pg_advisory_xact_lock(1105, 3);

DO $$
DECLARE
    hoy DATE := (now() AT TIME ZONE 'America/Santiago')::date;
    base DATE := greatest(hoy, current_setting('app.demo_fecha')::date);
    correos TEXT[] := ARRAY['p.silva.demo@escuelamilitar.cl','f.torres.demo@escuelamilitar.cl',
                            'j.molina.demo@escuelamilitar.cl','s.rojas.demo@escuelamilitar.cl'];
    nombres TEXT[] := ARRAY['Paula Silva','Felipe Torres','Javiera Molina','Sebastián Rojas'];
    companias TEXT[] := ARRAY['Alfa','Bravo','Charlie','Delta'];
    grados TEXT[] := ARRAY['CABO','CABO','TENIENTE','CABO'];
    titulos TEXT[] := ARRAY['Encuentro de atletismo','Copa de básquetbol','Copa de vóleibol','Torneo de fútbol',
        'Torneo de tenis','Encuentro de rugby','Copa de baby fútbol','Desafío de pentatlón','Torneo de futbolito','Jornada multideportiva'];
    tipos TEXT[] := ARRAY['Pista de atletismo','Gimnasio de básquetbol','Gimnasio de vóleibol','Cancha de fútbol',
        'Cancha de tenis','Cancha de rugby','Cancha de baby fútbol','Pentatlón militar','Cancha de futbolito','Multicancha techada'];
    disciplinas TEXT[] := ARRAY['Atletismo','Básquetbol','Vóleibol','Fútbol','Tenis','Rugby','Fútbol','Otra','Fútbol','Otra'];
    estados TEXT[] := ARRAY['PENDIENTE','PENDIENTE','PENDIENTE','CONFIRMADA','CONFIRMADA','CONFIRMADA',
                           'RECHAZADA','RECHAZADA','CANCELADA','EXPIRADA'];
    ids BIGINT[] := ARRAY[]::BIGINT[];
    eventos_demo BIGINT[] := ARRAY[]::BIGINT[];
    clave TEXT;
    i INTEGER; uid BIGINT; cid BIGINT; eid BIGINT; equipo BIGINT;
    hora INTEGER; v_fecha DATE; inicio TIMESTAMPTZ;
    compartida_c BIGINT; compartida_h INTEGER; compartida_f DATE;
BEGIN
    IF (SELECT count(*) FROM usuarios WHERE correo = ANY(correos)) = 4
       AND (SELECT count(*) FROM reservas r JOIN usuarios u ON u.id=r.usuario_id WHERE u.correo=ANY(correos)) >= 10 THEN
        RAISE NOTICE 'La carga de presentación ya existe. No se duplican ni se restauran los datos editados.';
        RETURN;
    END IF;
    IF EXISTS(SELECT 1 FROM usuarios WHERE correo=ANY(correos)) THEN
        RAISE EXCEPTION 'Alguna cuenta demo ya existe sin la carga completa. Revisar antes de agregar datos.';
    END IF;
    SELECT password_hash INTO clave FROM usuarios WHERE correo='m.leiva@escuelamilitar.cl';
    IF clave IS NULL THEN RAISE EXCEPTION 'Primero carga las cuentas ficticias de la aplicación.'; END IF;
    FOR i IN 1..4 LOOP
        INSERT INTO usuarios(nombre,correo,password_hash,rol,grado,compania,activo,creado_en)
            VALUES(nombres[i],correos[i],clave,'CADETE',grados[i],companias[i],true,now()) RETURNING id INTO uid;
        ids := array_append(ids,uid);
    END LOOP;

    -- Diez eventos futuros, con instalaciones apropiadas, cupo libre y dos horas de duración.
    FOR i IN 1..10 LOOP
        v_fecha := base + 1 + ((i-1)/2);
        SELECT c.id,h INTO cid,hora FROM canchas c CROSS JOIN generate_series(8,16) h
        WHERE c.activa AND c.estado='HABILITADA' AND c.tipo=tipos[i]
          AND c.hora_apertura<=h AND c.hora_cierre>=h+2
          AND (c.dias_activos & (1 << (extract(isodow FROM v_fecha)::integer-1)))<>0
          AND (c.bloques_disponibles & ((1 << h)|(1 << (h+1))))=((1 << h)|(1 << (h+1)))
          AND NOT EXISTS(SELECT 1 FROM reservas r WHERE r.cancha_id=c.id AND r.fecha=v_fecha
              AND r.estado IN ('PENDIENTE','CONFIRMADA') AND substring(r.bloque_horario,1,2)::integer IN (h,h+1))
          AND NOT EXISTS(SELECT 1 FROM eventos e JOIN evento_canchas ec ON ec.evento_id=e.id
              WHERE ec.cancha_id=c.id AND e.activo AND e.fecha=v_fecha AND e.hora_inicio<h+2 AND e.hora_fin>h)
        ORDER BY c.id,h LIMIT 1;
        IF cid IS NULL THEN RAISE EXCEPTION 'No hay horario libre para el evento demo %; se revierte toda la carga.',i; END IF;
        INSERT INTO eventos(titulo,descripcion,fecha,hora_inicio,hora_fin,disciplina,cupo_equipos,minimo_integrantes,activo)
            VALUES('Demo · '||titulos[i],'Datos ficticios para la presentación DSY1105. Inscripción de equipos de distintas compañías.',
                   v_fecha,hora,hora+2,disciplinas[i],4,2,true) RETURNING id INTO eid;
        INSERT INTO evento_canchas(evento_id,cancha_id) VALUES(eid,cid);
        eventos_demo := array_append(eventos_demo,eid);
    END LOOP;

    -- Dos equipos de ejemplo; el resto de los cupos queda disponible para la demo en vivo.
    FOR i IN 1..2 LOOP
        INSERT INTO equipos(evento_id,capitan_id,nombre,compania)
            VALUES(eventos_demo[1],ids[i*2-1],CASE WHEN i=1 THEN 'Demo · Cordillera' ELSE 'Demo · Horizonte' END,'Mixta') RETURNING id INTO equipo;
        INSERT INTO equipo_integrantes(equipo_id,usuario_id) VALUES(equipo,ids[i*2-1]),(equipo,ids[i*2]);
    END LOOP;

    -- Tres pendientes (dos compiten por el mismo bloque), tres confirmadas y cuatro de historial.
    FOR i IN 1..10 LOOP
        uid := ids[((i-1)%4)+1];
        v_fecha := CASE WHEN i=10 THEN hoy-1 ELSE base+1+((i-1)/4) END;
        IF i=2 THEN
            cid := compartida_c; hora := compartida_h; v_fecha := compartida_f;
        ELSE
            SELECT c.id,h INTO cid,hora FROM canchas c CROSS JOIN generate_series(8,17) h
            WHERE c.activa AND c.estado='HABILITADA' AND c.hora_apertura<=h AND c.hora_cierre>h
              AND (c.dias_activos & (1 << (extract(isodow FROM v_fecha)::integer-1)))<>0
              AND (c.bloques_disponibles & (1 << h))<>0
              AND NOT EXISTS(SELECT 1 FROM reservas r WHERE r.fecha=v_fecha AND r.estado IN ('PENDIENTE','CONFIRMADA')
                  AND substring(r.bloque_horario,1,2)::integer=h AND (r.cancha_id=c.id OR r.usuario_id=uid))
              AND NOT EXISTS(SELECT 1 FROM eventos e JOIN evento_canchas ec ON ec.evento_id=e.id
                  WHERE ec.cancha_id=c.id AND e.activo AND e.fecha=v_fecha AND h>=e.hora_inicio AND h<e.hora_fin)
              AND NOT EXISTS(SELECT 1 FROM esperas es WHERE es.cancha_id=c.id AND es.fecha=v_fecha AND substring(es.bloque_horario,1,2)::integer=h)
            ORDER BY c.id,h LIMIT 1;
        END IF;
        IF cid IS NULL THEN RAISE EXCEPTION 'No hay horario libre para la solicitud demo %; se revierte toda la carga.',i; END IF;
        IF i=1 THEN compartida_c:=cid; compartida_h:=hora; compartida_f:=v_fecha; END IF;
        inicio := CASE WHEN i=10 THEN now()-interval '2 days' ELSE now() END;
        INSERT INTO reservas(cancha_id,usuario_id,fecha,bloque_horario,estado,creado_en,semana_solicitud,motivo_rechazo)
            VALUES(cid,uid,v_fecha,lpad(hora::text,2,'0')||':00-'||lpad((hora+1)::text,2,'0')||':00',estados[i],inicio,
                date_trunc('week',inicio AT TIME ZONE 'America/Santiago')::date,
                CASE WHEN estados[i]='RECHAZADA' THEN 'Solicitud ficticia rechazada para mostrar el historial.' ELSE NULL END);
    END LOOP;
    INSERT INTO notificaciones(usuario_id,mensaje,leida,creado_en,titulo,tipo)
        SELECT id,'Se agregaron cuatro usuarios, diez eventos y diez solicitudes ficticias para el 2 de diciembre.',false,now(),
               'Datos de presentación listos','EVENTOS' FROM usuarios WHERE rol='ADMIN' AND activo;
END $$;

SELECT json_build_object('usuarios_totales',(SELECT count(*) FROM usuarios),
    'eventos_totales',(SELECT count(*) FROM eventos),'solicitudes_totales',(SELECT count(*) FROM reservas),
    'estados',(SELECT json_object_agg(estado,cantidad) FROM (SELECT estado,count(*) cantidad FROM reservas GROUP BY estado) r));
COMMIT;
