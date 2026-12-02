-- Migration 004: Protect Lost Report Resolution
-- Ensures that ONLY the student who posted a lost report can mark it as resolved.
-- Admins, Managers, and other students are prevented from changing a lost report's status to 'resolved'.

create or replace function public.lf_protect_lost_resolution()
returns trigger as $$
declare
  kv record;
  old_status text;
  owner_uid text;
begin
  -- Case 1: Per-user report document (col = 'data/users/<uid>', id = 'rep_<reportId>')
  if new.col like 'data/users/%' and new.id like 'rep_%' and coalesce(new.data->>'kind', '') = 'lost' then
    owner_uid := coalesce(nullif(new.data->>'studentId', ''), split_part(new.col, '/', 3));
    if tg_op = 'INSERT' then
      if coalesce(new.data->>'status', '') = 'resolved' and (coalesce(auth.uid()::text, '') <> owner_uid or public.lf_is_admin()) then
        raise exception 'Only the student who posted this lost report can mark it as resolved.';
      end if;
    elsif tg_op = 'UPDATE' then
      if coalesce(new.data->>'status', '') = 'resolved' and coalesce(old.data->>'status', '') <> 'resolved' then
        if coalesce(auth.uid()::text, '') <> owner_uid or public.lf_is_admin() then
          raise exception 'Only the student who posted this lost report can mark it as resolved.';
        end if;
      end if;
    end if;
  end if;

  -- Case 2: Shared 'lost' collection document (id = student uid with map of reports, or direct report doc)
  if new.col = 'lost' then
    if new.data ? 'kind' and coalesce(new.data->>'kind', '') = 'lost' then
      owner_uid := coalesce(nullif(new.data->>'studentId', ''), new.id);
      if coalesce(new.data->>'status', '') = 'resolved' and (tg_op = 'INSERT' or coalesce(old.data->>'status', '') <> 'resolved') then
        if coalesce(auth.uid()::text, '') <> owner_uid or public.lf_is_admin() then
          raise exception 'Only the student who posted this lost report can mark it as resolved.';
        end if;
      end if;
    else
      for kv in select key, value from jsonb_each(new.data) loop
        if jsonb_typeof(kv.value) = 'object' and coalesce(kv.value->>'kind', '') = 'lost' then
          owner_uid := coalesce(nullif(kv.value->>'studentId', ''), new.id);
          old_status := case when tg_op = 'UPDATE' and old.data ? kv.key then coalesce(old.data->kv.key->>'status', '') else '' end;
          if coalesce(kv.value->>'status', '') = 'resolved' and old_status <> 'resolved' then
            if coalesce(auth.uid()::text, '') <> owner_uid or public.lf_is_admin() then
              raise exception 'Only the student who posted this lost report can mark it as resolved.';
            end if;
          end if;
        end if;
      end loop;
    end if;
  end if;

  return new;
end;
$$ language plpgsql security definer;

drop trigger if exists tr_protect_lost_resolution on public.docs;
create trigger tr_protect_lost_resolution
before insert or update on public.docs
for each row
execute function public.lf_protect_lost_resolution();
