-- Migration 003: Protect Student Identity Records
-- Ensures that students can only update their contact number and year of study.
-- Name, roll number, department, and profile photo are verified college records and can only be updated by a Manager.

create or replace function public.lf_protect_student_identity()
returns trigger as $$
begin
  -- When inserting or updating a profile document, if the actor is NOT a manager:
  if (new.col = 'profiles' or (new.col like 'data/users/%' and new.id = 'profile')) and not public.lf_is_manager() then
    if tg_op = 'INSERT' then
      new.data = new.data - 'photo';
      return new;
    end if;
    -- Preserve verified name, roll, dept, and photo from old record if present
    if old.data is not null then
      if old.data ? 'name' then
        new.data = jsonb_set(new.data, '{name}', old.data->'name');
      end if;
      if old.data ? 'roll' then
        new.data = jsonb_set(new.data, '{roll}', old.data->'roll');
      end if;
      if old.data ? 'dept' then
        new.data = jsonb_set(new.data, '{dept}', old.data->'dept');
      end if;
      if old.data ? 'photo' then
        new.data = jsonb_set(new.data, '{photo}', old.data->'photo');
      else
        new.data = new.data - 'photo';
      end if;
    end if;
  end if;
  return new;
end;
$$ language plpgsql security definer;

drop trigger if exists tr_protect_student_identity on public.docs;
create trigger tr_protect_student_identity
before insert or update on public.docs
for each row
execute function public.lf_protect_student_identity();
