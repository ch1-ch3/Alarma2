// Función "limpiar-audios" de Supabase (Edge Function, plan gratis).
// Borra del depósito "audios" lo que dice public.audios_para_borrar() (ver servicio/esquema.sql, F5).
// La llama el reloj del servicio una vez por hora. No recibe datos: cualquiera que la llame
// solo provoca la misma limpieza. Se publica con "verificar JWT" apagado.
import { createClient } from "jsr:@supabase/supabase-js@2";

Deno.serve(async () => {
  const sb = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
  const { data, error } = await sb.rpc("audios_para_borrar");
  if (error) return Response.json({ error: error.message }, { status: 500 });
  const rutas: string[] = (data ?? []).map((r: unknown) => typeof r === "string" ? r : Object.values(r as object)[0] as string);
  let borrados = 0;
  const fallas: string[] = [];
  for (let i = 0; i < rutas.length; i += 100) {
    const { data: d, error: e } = await sb.storage.from("audios").remove(rutas.slice(i, i + 100));
    if (e) fallas.push(e.message); else borrados += d?.length ?? 0;
  }
  console.log("limpiar-audios: " + rutas.length + " para borrar, " + borrados + " borrados");
  return Response.json({ candidatos: rutas.length, borrados, fallas });
});
