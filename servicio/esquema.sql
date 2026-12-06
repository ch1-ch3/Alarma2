-- Alarma2: tablas y reglas del servicio (Supabase). Se pega en el editor SQL del proyecto.
-- Reglas: cada uno cambia solo lo suyo; las alarmas las ven solo los amigos;
-- al borrar la amistad se corta el acceso en el acto (la regla se evalúa en cada lectura).

-- Perfiles: un @ID único y un nombre visible por cuenta.
create table if not exists public.perfiles (
  id uuid primary key references auth.users (id) on delete cascade,
  usuario text not null unique check (usuario ~ '^[a-z0-9_.]{3,20}$'),
  nombre text not null check (char_length(nombre) between 1 and 40),
  creado timestamptz not null default now()
);

-- Amistades: una fila por par. Estado 'pendiente' (solicitud de -> para) o 'aceptada'.
create table if not exists public.amistades (
  de uuid not null references public.perfiles (id) on delete cascade,
  para uuid not null references public.perfiles (id) on delete cascade,
  estado text not null default 'pendiente' check (estado in ('pendiente', 'aceptada')),
  creado timestamptz not null default now(),
  primary key (de, para),
  check (de <> para)
);
-- Una sola fila por par, sin importar quién pidió.
create unique index if not exists amistades_par on public.amistades (least(de, para), greatest(de, para));

-- Alarmas subidas por su dueño (copia; la que suena es la del celular).
create table if not exists public.alarmas (
  dueno uuid not null references public.perfiles (id) on delete cascade default auth.uid(),
  local_id int not null,
  hora int not null check (hora between 0 and 23),
  minuto int not null check (minuto between 0 and 59),
  dias int not null default 0,          -- bits: lunes=1 ... domingo=64; 0 = una sola vez
  activa boolean not null default true,
  proximo timestamptz,                  -- próximo disparo según el celular del dueño
  actualizado timestamptz not null default now(),
  primary key (dueno, local_id)
);

-- ¿a y b son amigos (aceptada)?
create or replace function public.son_amigos(a uuid, b uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (
    select 1 from public.amistades
    where estado = 'aceptada' and ((de = a and para = b) or (de = b and para = a))
  );
$$;
revoke all on function public.son_amigos(uuid, uuid) from public, anon;
grant execute on function public.son_amigos(uuid, uuid) to authenticated;

alter table public.perfiles enable row level security;
alter table public.amistades enable row level security;
alter table public.alarmas enable row level security;

-- Nadie sin cuenta toca nada.
revoke all on public.perfiles, public.amistades, public.alarmas from anon;
grant select, insert, update, delete on public.perfiles, public.amistades, public.alarmas to authenticated;

-- Perfiles: con cuenta se puede buscar por @ID (solo @ID y nombre); cada uno crea y cambia el suyo.
drop policy if exists perfiles_ver on public.perfiles;
create policy perfiles_ver on public.perfiles for select to authenticated using (true);
drop policy if exists perfiles_crear on public.perfiles;
create policy perfiles_crear on public.perfiles for insert to authenticated with check (id = auth.uid());
drop policy if exists perfiles_cambiar on public.perfiles;
create policy perfiles_cambiar on public.perfiles for update to authenticated using (id = auth.uid()) with check (id = auth.uid());

-- Amistades: cada uno ve las suyas; solo pide a nombre propio; solo el que recibe acepta;
-- cualquiera de los dos borra (rechazar, cancelar o sacar amigo).
drop policy if exists amistades_ver on public.amistades;
create policy amistades_ver on public.amistades for select to authenticated using (auth.uid() in (de, para));
drop policy if exists amistades_pedir on public.amistades;
create policy amistades_pedir on public.amistades for insert to authenticated with check (de = auth.uid() and estado = 'pendiente');
drop policy if exists amistades_aceptar on public.amistades;
create policy amistades_aceptar on public.amistades for update to authenticated using (para = auth.uid()) with check (para = auth.uid() and estado = 'aceptada');
drop policy if exists amistades_borrar on public.amistades;
create policy amistades_borrar on public.amistades for delete to authenticated using (auth.uid() in (de, para));

-- Que al aceptar no se pueda cambiar quién es quién.
create or replace function public.amistad_fija() returns trigger language plpgsql as $$
begin
  if new.de <> old.de or new.para <> old.para then
    raise exception 'no se puede cambiar la amistad';
  end if;
  return new;
end $$;
drop trigger if exists amistad_fija on public.amistades;
create trigger amistad_fija before update on public.amistades for each row execute function public.amistad_fija();

-- Alarmas: el dueño hace todo con las suyas; los amigos solo las ven.
drop policy if exists alarmas_dueno on public.alarmas;
create policy alarmas_dueno on public.alarmas for all to authenticated using (dueno = auth.uid()) with check (dueno = auth.uid());
drop policy if exists alarmas_amigos on public.alarmas;
create policy alarmas_amigos on public.alarmas for select to authenticated using (public.son_amigos(auth.uid(), dueno));

-- Aceptar una solicitud recibida (corre con los permisos de quien llama: las reglas de arriba siguen valiendo).
create or replace function public.aceptar_amistad(otro uuid) returns void
language sql security invoker set search_path = public as $$
  update public.amistades set estado = 'aceptada' where de = otro and para = auth.uid() and estado = 'pendiente';
$$;
revoke all on function public.aceptar_amistad(uuid) from public, anon;
grant execute on function public.aceptar_amistad(uuid) to authenticated;


-- =====================================================================
-- F3: el complot (propuestas, votos, audios y cierre automático)
-- Se puede correr de nuevo sin romper nada.
-- Regla de oro: el dueño de una alarma no ve propuestas, votos ni audios de sus alarmas.
-- Nada de esto participa en hacer sonar la alarma.
-- =====================================================================

-- Zona horaria del celular del dueño, para saber qué día es "mañana" en su casa.
alter table public.alarmas add column if not exists zona text not null default 'America/Argentina/Buenos_Aires';

-- Próxima vez que suena después de "desde", según hora, minuto, días y zona. No tiene en cuenta posponer.
create or replace function public.proximo_sonar(h int, m int, d int, z text, desde timestamptz) returns timestamptz
language plpgsql stable set search_path = public as $$
declare
  dia date := (desde at time zone z)::date;
  t timestamptz;
begin
  for i in 0..8 loop
    t := ((dia + i) + make_time(h, m, 0)) at time zone z;
    -- días: lunes = bit 0 ... domingo = bit 6 (isodow: lunes = 1 ... domingo = 7)
    if t > desde and (d = 0 or (d & (1 << (extract(isodow from dia + i)::int - 1))) <> 0) then
      return t;
    end if;
  end loop;
  return null;
end $$;

-- Votaciones: una por alarma y por día. Se abre sola y se cierra 15 min antes de "sonar".
create table if not exists public.votaciones (
  id bigint generated always as identity primary key,
  dueno uuid not null,
  local_id int not null,
  sonar timestamptz not null,                 -- cuándo suena (el cierre es 15 min antes)
  estado text not null default 'abierta' check (estado in ('abierta', 'cerrada')),
  ganadora uuid,                              -- propuesta ganadora (vacío si nadie propuso)
  orden uuid[] not null default '{}',         -- todas, de la ganadora a la última (para posponer en F4)
  cerrada_en timestamptz,
  creada timestamptz not null default now(),
  foreign key (dueno, local_id) references public.alarmas (dueno, local_id) on delete cascade
);
create index if not exists votaciones_alarma on public.votaciones (dueno, local_id, sonar desc);
create index if not exists votaciones_abiertas on public.votaciones (sonar) where estado = 'abierta';

-- Propuestas: una por amigo y por votación, definitiva (no hay reglas para cambiar ni borrar).
create table if not exists public.propuestas (
  id uuid primary key default gen_random_uuid(),
  votacion bigint not null references public.votaciones (id) on delete cascade,
  autor uuid not null default auth.uid() references public.perfiles (id) on delete cascade,
  tipo text not null check (tipo in ('grabado', 'subido', 'banco')),
  banco text,                                 -- sonido del banco (viene dentro de la app)
  audio text,                                 -- archivo en el depósito "audios": <votacion>/<autor>.wav
  nombre text not null check (char_length(nombre) between 1 and 40),
  duracion_ms int not null check (duracion_ms between 300 and 30000),
  creado timestamptz not null default clock_timestamp(),
  unique (votacion, autor),
  unique (id, votacion),
  check ((tipo = 'banco') = (banco is not null)),
  check (tipo = 'banco' or audio is not null)
);
-- Un sonido del banco se propone una sola vez por votación ("ya lo propusieron").
create unique index if not exists propuestas_banco_unico on public.propuestas (votacion, banco) where banco is not null;

-- Votos: uno por persona y por votación; se cambia pisándolo. Se vale votarse a sí mismo.
create table if not exists public.votos (
  votacion bigint not null references public.votaciones (id) on delete cascade,
  votante uuid not null default auth.uid() references public.perfiles (id) on delete cascade,
  propuesta uuid not null,
  creado timestamptz not null default now(),
  primary key (votacion, votante),
  foreign key (propuesta, votacion) references public.propuestas (id, votacion) on delete cascade
);

-- ¿Puedo ver esta votación? Solo los amigos del dueño (el dueño nunca: no es amigo de sí mismo).
create or replace function public.puede_ver(v bigint) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (select 1 from public.votaciones x where x.id = v and public.son_amigos(auth.uid(), x.dueno));
$$;

-- ¿Puedo proponer o votar? Amigo del dueño, votación abierta y faltan más de 15 min.
create or replace function public.puede_complotar(v bigint) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (
    select 1 from public.votaciones x
    where x.id = v and x.estado = 'abierta' and x.sonar - interval '15 minutes' > now()
      and public.son_amigos(auth.uid(), x.dueno)
  );
$$;

-- Número de votación sacado de la ruta de un audio ("123/uuid.wav" -> 123); vacío si no sirve.
create or replace function public.votacion_de_ruta(ruta text) returns bigint
language sql immutable set search_path = public as $$
  select case when split_part(ruta, '/', 1) ~ '^[0-9]{1,18}$' then split_part(ruta, '/', 1)::bigint end;
$$;

revoke all on function public.puede_ver(bigint), public.puede_complotar(bigint), public.votacion_de_ruta(text) from public, anon;
grant execute on function public.puede_ver(bigint), public.puede_complotar(bigint), public.votacion_de_ruta(text) to authenticated;

alter table public.votaciones enable row level security;
alter table public.propuestas enable row level security;
alter table public.votos enable row level security;
revoke all on public.votaciones, public.propuestas, public.votos from anon, authenticated;
grant select on public.votaciones to authenticated;           -- las abre y cierra solo el servicio
grant select, insert on public.propuestas to authenticated;   -- sin cambiar ni borrar
grant select, insert, update on public.votos to authenticated;

drop policy if exists votaciones_ver on public.votaciones;
create policy votaciones_ver on public.votaciones for select to authenticated using (public.son_amigos(auth.uid(), dueno));

drop policy if exists propuestas_ver on public.propuestas;
create policy propuestas_ver on public.propuestas for select to authenticated using (public.puede_ver(votacion));
drop policy if exists propuestas_crear on public.propuestas;
create policy propuestas_crear on public.propuestas for insert to authenticated with check (
  autor = auth.uid() and public.puede_complotar(votacion)
  and (audio is null or audio = votacion::text || '/' || auth.uid()::text || '.wav')
);

drop policy if exists votos_ver on public.votos;
create policy votos_ver on public.votos for select to authenticated using (public.puede_ver(votacion));
drop policy if exists votos_crear on public.votos;
create policy votos_crear on public.votos for insert to authenticated with check (votante = auth.uid() and public.puede_complotar(votacion));
drop policy if exists votos_cambiar on public.votos;
create policy votos_cambiar on public.votos for update to authenticated
  using (votante = auth.uid()) with check (votante = auth.uid() and public.puede_complotar(votacion));

-- Abre, corre o cancela la votación pendiente de una alarma según sus datos actuales.
--  * Apagada o borrada: se cancela el complot pendiente y se pierden las propuestas.
--  * Sin votación pendiente (o la de hoy ya sonó): se abre la del próximo día que suena.
--  * Cambió la hora: propuestas y votos se mantienen y se corre el cierre.
--    Si ya había cerrado y la corrió para más tarde, se reabre.
create or replace function public.preparar_votacion(p_dueno uuid, p_local int) returns void
language plpgsql security definer set search_path = public as $$
declare
  a public.alarmas;
  v public.votaciones;
  prox timestamptz;
begin
  select * into a from public.alarmas where dueno = p_dueno and local_id = p_local;
  if not found then return; end if;
  select * into v from public.votaciones
    where dueno = p_dueno and local_id = p_local and sonar > now() order by sonar desc limit 1;
  if not a.activa then
    delete from public.votaciones where dueno = p_dueno and local_id = p_local and sonar > now();
    return;
  end if;
  prox := public.proximo_sonar(a.hora, a.minuto, a.dias, a.zona, now());
  if prox is null then return; end if;
  if v.id is null then
    insert into public.votaciones (dueno, local_id, sonar) values (p_dueno, p_local, prox);
  elsif v.sonar <> prox then
    if v.estado = 'cerrada' and prox > v.sonar then
      update public.votaciones set sonar = prox, estado = 'abierta', ganadora = null, orden = '{}', cerrada_en = null where id = v.id;
    else
      update public.votaciones set sonar = prox where id = v.id;
    end if;
  end if;
end $$;
revoke all on function public.preparar_votacion(uuid, int) from public, anon, authenticated;

-- Cada vez que el dueño sube o cambia una alarma, se acomoda su votación.
create or replace function public.alarma_cambio() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  perform public.preparar_votacion(new.dueno, new.local_id);
  return null;
end $$;
revoke all on function public.alarma_cambio() from public, anon, authenticated;
drop trigger if exists alarma_cambio on public.alarmas;
create trigger alarma_cambio after insert or update on public.alarmas for each row execute function public.alarma_cambio();

-- Cierre: gana la más votada; empate, la propuesta primero; una sola sin votos, esa.
-- Guarda también el orden completo. Después abre la votación siguiente de las que se repiten y ya sonaron.
create or replace function public.cerrar_votaciones() returns int
language plpgsql security definer set search_path = public as $$
declare
  v record;
  lista uuid[];
  n int := 0;
begin
  for v in select id from public.votaciones
           where estado = 'abierta' and sonar - interval '15 minutes' <= now()
           for update skip locked loop
    select coalesce(array_agg(p.id order by coalesce(c.n, 0) desc, p.creado, p.id), '{}') into lista
    from public.propuestas p
    left join (select propuesta, count(*) as n from public.votos where votacion = v.id group by propuesta) c on c.propuesta = p.id
    where p.votacion = v.id;
    update public.votaciones set estado = 'cerrada', ganadora = lista[1], orden = lista, cerrada_en = now() where id = v.id;
    n := n + 1;
  end loop;
  perform public.preparar_votacion(a.dueno, a.local_id) from public.alarmas a
  where a.activa and a.dias <> 0
    and not exists (select 1 from public.votaciones x where x.dueno = a.dueno and x.local_id = a.local_id and x.sonar > now());
  return n;
end $$;
revoke all on function public.cerrar_votaciones() from public, anon, authenticated;

-- Al dejar de ser amigos: se borran sus propuestas y votos de las votaciones pendientes del otro.
create or replace function public.amistad_borrada() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  delete from public.votos o using public.votaciones x
   where o.votacion = x.id and x.sonar > now()
     and ((o.votante = old.de and x.dueno = old.para) or (o.votante = old.para and x.dueno = old.de));
  delete from public.propuestas p using public.votaciones x
   where p.votacion = x.id and x.sonar > now()
     and ((p.autor = old.de and x.dueno = old.para) or (p.autor = old.para and x.dueno = old.de));
  return null;
end $$;
revoke all on function public.amistad_borrada() from public, anon, authenticated;
drop trigger if exists amistad_borrada on public.amistades;
create trigger amistad_borrada after delete on public.amistades for each row execute function public.amistad_borrada();

-- Depósito de audios (privado). Archivo: <votacion>/<autor>.wav, hasta 2 MB.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('audios', 'audios', false, 2000000, array['audio/wav', 'audio/x-wav'])
on conflict (id) do update set public = false, file_size_limit = excluded.file_size_limit, allowed_mime_types = excluded.allowed_mime_types;

-- Subir: solo a su propio nombre, en una votación abierta de un amigo.
-- Pisar o leer el propio archivo: solo mientras todavía no mandó la propuesta (por si se cortó la subida).
create or replace function public.audio_propio_sin_mandar(ruta text) returns boolean
language sql stable security definer set search_path = public as $$
  select split_part(ruta, '/', 2) = auth.uid()::text || '.wav'
     and public.puede_complotar(public.votacion_de_ruta(ruta))
     and not exists (select 1 from public.propuestas p where p.votacion = public.votacion_de_ruta(ruta) and p.autor = auth.uid());
$$;
-- Escuchar: los amigos del dueño, y solo audios de propuestas que siguen en pie.
create or replace function public.audio_visible(ruta text) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (select 1 from public.propuestas p where p.audio = ruta and public.puede_ver(p.votacion));
$$;
revoke all on function public.audio_propio_sin_mandar(text), public.audio_visible(text) from public, anon;
grant execute on function public.audio_propio_sin_mandar(text), public.audio_visible(text) to authenticated;

drop policy if exists audios_subir on storage.objects;
create policy audios_subir on storage.objects for insert to authenticated
  with check (bucket_id = 'audios' and public.audio_propio_sin_mandar(name));
drop policy if exists audios_pisar on storage.objects;
create policy audios_pisar on storage.objects for update to authenticated
  using (bucket_id = 'audios' and public.audio_propio_sin_mandar(name))
  with check (bucket_id = 'audios' and public.audio_propio_sin_mandar(name));
drop policy if exists audios_ver on storage.objects;
create policy audios_ver on storage.objects for select to authenticated
  using (bucket_id = 'audios' and (public.audio_visible(name) or public.audio_propio_sin_mandar(name)));

-- Cierre automático: Supabase Cron, una vez por minuto (incluido en el plan gratis).
create extension if not exists pg_cron;
select cron.schedule('cerrar_votaciones', '* * * * *', 'select public.cerrar_votaciones()');

-- Abrir la votación de las alarmas que ya estaban subidas.
select public.preparar_votacion(dueno, local_id) from public.alarmas;


-- =====================================================================
-- F4: retirar el voto y que el dueño baje el sonido ganador al cerrar
-- Se puede correr de nuevo sin romper nada.
-- =====================================================================

-- Retirar el voto (D17): solo el propio y con la votación abierta.
grant delete on public.votos to authenticated;
drop policy if exists votos_retirar on public.votos;
create policy votos_retirar on public.votos for delete to authenticated
  using (votante = auth.uid() and public.puede_complotar(votacion));

-- Lo que el celular del dueño necesita para sonar: la votación ya cerrada de su alarma
-- y el orden de los sonidos (ganador primero). Solo lo mínimo para tocarlos: ni nombre ni autor
-- (eso se revela en F5). Antes del cierre devuelve nada: el dueño no puede espiar.
create or replace function public.mis_sonidos(p_local int)
returns table (votacion bigint, sonar timestamptz, posicion int, propuesta uuid, banco text, audio text)
language sql stable security definer set search_path = public as $$
  with v as (
    select x.id, x.sonar, x.orden from public.votaciones x
    where x.dueno = auth.uid() and x.local_id = p_local and x.estado = 'cerrada'
      and x.sonar > now() - interval '3 hours'
    order by x.sonar desc limit 1
  )
  select v.id, v.sonar, o.n::int, p.id, p.banco, p.audio
  from v
  left join lateral unnest(v.orden) with ordinality as o(pid, n) on true
  left join public.propuestas p on p.id = o.pid
  order by o.n;
$$;
revoke all on function public.mis_sonidos(int) from public, anon;
grant execute on function public.mis_sonidos(int) to authenticated;

-- El dueño puede bajar los audios de sus alarmas solo cuando la votación ya cerró.
create or replace function public.audio_del_dueno(ruta text) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (
    select 1 from public.propuestas p join public.votaciones x on x.id = p.votacion
    where p.audio = ruta and x.dueno = auth.uid() and x.estado = 'cerrada'
  );
$$;
revoke all on function public.audio_del_dueno(text) from public, anon;
grant execute on function public.audio_del_dueno(text) to authenticated;

drop policy if exists audios_ver on storage.objects;
create policy audios_ver on storage.objects for select to authenticated
  using (bucket_id = 'audios' and (public.audio_visible(name) or public.audio_propio_sin_mandar(name) or public.audio_del_dueno(name)));


-- =====================================================================
-- F5: la revelación, los casos del dueño y la limpieza de audios
-- Se puede correr de nuevo sin romper nada.
-- Cambiar la hora y apagar o borrar ya lo resuelven preparar_votacion (F3) y el borrado en cascada:
--  * cambia la hora: propuestas y votos siguen, se corre el cierre (y se reabre si la corrió para más tarde);
--  * apaga la alarma: se borra el complot pendiente (sonar > ahora) con sus propuestas y votos;
--  * borra la alarma: se borran sus votaciones, propuestas y votos.
-- =====================================================================

-- Cuándo vio el dueño la revelación (desde ahí sus audios se pueden borrar del depósito).
alter table public.votaciones add column if not exists revelada timestamptz;

-- La revelación de una alarma propia: quién propuso cada sonido, cómo se llama y quiénes lo votaron,
-- del ganador al último. Solo después de la hora en que sonaba (antes devuelve nada: no se puede espiar).
-- p_sonar: la hora en que sonó (o tenía que sonar) según el celular; se acepta 2 min de diferencia.
create or replace function public.revelacion(p_local int, p_sonar timestamptz) returns jsonb
language plpgsql stable security definer set search_path = public as $$
declare
  v public.votaciones;
  r jsonb;
begin
  select * into v from public.votaciones x
   where x.dueno = auth.uid() and x.local_id = p_local and x.estado = 'cerrada' and x.sonar <= now()
     and x.sonar between p_sonar - interval '2 minutes' and p_sonar + interval '2 minutes'
   order by x.sonar desc limit 1;
  if v.id is null then return null; end if;
  select jsonb_build_object(
    'votacion', v.id, 'sonar', v.sonar,
    'propuestas', coalesce(jsonb_agg(jsonb_build_object(
      'id', p.id, 'posicion', o.n, 'nombre', p.nombre, 'tipo', p.tipo, 'banco', p.banco, 'audio', p.audio,
      'autor', jsonb_build_object('usuario', a.usuario, 'nombre', a.nombre),
      'votantes', coalesce((select jsonb_agg(jsonb_build_object('usuario', q.usuario, 'nombre', q.nombre) order by w.creado)
                            from public.votos w join public.perfiles q on q.id = w.votante
                            where w.votacion = v.id and w.propuesta = p.id), '[]'::jsonb)
    ) order by o.n), '[]'::jsonb))
  into r
  from unnest(v.orden) with ordinality as o(pid, n)
  join public.propuestas p on p.id = o.pid
  join public.perfiles a on a.id = p.autor;
  return r;
end $$;
revoke all on function public.revelacion(int, timestamptz) from public, anon;
grant execute on function public.revelacion(int, timestamptz) to authenticated;

-- El celular del dueño avisa que ya mostró la revelación (y guardó los audios en el celular).
create or replace function public.marcar_revelada(p_votacion bigint) returns void
language sql security definer set search_path = public as $$
  update public.votaciones set revelada = coalesce(revelada, now())
  where id = p_votacion and dueno = auth.uid() and estado = 'cerrada' and sonar <= now();
$$;
revoke all on function public.marcar_revelada(bigint) from public, anon;
grant execute on function public.marcar_revelada(bigint) to authenticated;

-- Audios del depósito que ya no hacen falta. Nunca el de un complot que el dueño todavía no vio
-- (salvo que haya pasado una semana).
create or replace function public.audios_para_borrar() returns setof text
language sql stable security definer set search_path = public as $$
  select o.name from storage.objects o
  left join public.votaciones x on x.id = public.votacion_de_ruta(o.name)
  where o.bucket_id = 'audios' and (
    -- complot cancelado (alarma apagada o borrada) o archivo con un nombre que no sirve
    (x.id is null and o.created_at < now() - interval '10 minutes')
    -- sin dueño: su propuesta se borró (amigo sacado, cuenta borrada) o la subida nunca se mandó
    or (x.id is not null
        and not exists (select 1 from public.propuestas p where p.audio = o.name)
        and (x.sonar < now() or o.created_at < now() - interval '1 hour'))
    -- complot terminado: el dueño ya vio la revelación, o pasó una semana
    or (x.id is not null and x.estado = 'cerrada' and x.sonar < now()
        and (x.revelada is not null or x.sonar < now() - interval '7 days'))
  );
$$;
revoke all on function public.audios_para_borrar() from public, anon, authenticated;
grant execute on function public.audios_para_borrar() to service_role;

-- Borrar archivos del depósito solo se puede por la vía de archivos de Supabase, no con SQL.
-- Lo hace la función "limpiar-audios" (servicio/limpiar-audios/index.ts, incluida en el plan gratis),
-- que este reloj llama una vez por hora.
create extension if not exists pg_net;
select cron.schedule('limpiar_audios', '7 * * * *', $$
  select net.http_post(
    url := 'https://rfyrrgfofqauygvgjumq.supabase.co/functions/v1/limpiar-audios',
    headers := '{"Content-Type": "application/json"}'::jsonb,
    body := '{}'::jsonb)
$$);
