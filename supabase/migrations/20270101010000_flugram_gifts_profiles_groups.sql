alter table public.profiles add column if not exists display_name text not null default '';
alter table public.profiles add column if not exists avatar_url text;
alter table public.user_gifts add column if not exists pinned boolean not null default false;

create table if not exists public.groups (
 id uuid primary key default gen_random_uuid(),
 title text not null check (length(trim(title)) between 1 and 80),
 owner_id uuid not null references auth.users(id) on delete cascade,
 created_at timestamptz not null default now()
);
create table if not exists public.group_members (
 group_id uuid not null references public.groups(id) on delete cascade,
 user_id uuid not null references auth.users(id) on delete cascade,
 role text not null default 'member' check (role in ('owner','member')),
 joined_at timestamptz not null default now(),
 primary key(group_id,user_id)
);
create table if not exists public.group_messages (
 id uuid primary key default gen_random_uuid(),
 group_id uuid not null references public.groups(id) on delete cascade,
 sender_id uuid not null references auth.users(id) on delete cascade,
 body text not null check(length(body) between 1 and 10000),
 created_at timestamptz not null default now()
);
alter table public.groups enable row level security;
alter table public.group_members enable row level security;
alter table public.group_messages enable row level security;

drop policy if exists "Group members can view groups" on public.groups;
create policy "Group members can view groups" on public.groups for select to authenticated
 using (exists(select 1 from public.group_members gm where gm.group_id=groups.id and gm.user_id=auth.uid()));
drop policy if exists "Members can view group membership" on public.group_members;
create policy "Members can view group membership" on public.group_members for select to authenticated
 using (exists(select 1 from public.group_members mine where mine.group_id=group_members.group_id and mine.user_id=auth.uid()));
drop policy if exists "Members can read group messages" on public.group_messages;
create policy "Members can read group messages" on public.group_messages for select to authenticated
 using (exists(select 1 from public.group_members gm where gm.group_id=group_messages.group_id and gm.user_id=auth.uid()));
drop policy if exists "Members can send group messages" on public.group_messages;
create policy "Members can send group messages" on public.group_messages for insert to authenticated
 with check (sender_id=auth.uid() and exists(select 1 from public.group_members gm where gm.group_id=group_messages.group_id and gm.user_id=auth.uid()));

create or replace function public.send_gift(p_gift_id text,p_recipient_username text)
returns jsonb language plpgsql security definer set search_path=public as $$
declare v_recipient uuid; v_price bigint; v_balance bigint;
begin
 if auth.uid() is null then raise exception 'not_authenticated'; end if;
 if exists(select 1 from public.profiles where user_id=auth.uid() and is_banned) then raise exception 'account_banned'; end if;
 select user_id into v_recipient from public.profiles
 where lower(username)=lower(trim(leading '@' from p_recipient_username)) and not is_banned;
 if v_recipient is null then raise exception 'recipient_not_found'; end if;
 select price_stars into v_price from public.gift_catalog where gift_id=p_gift_id and active;
 if v_price is null then raise exception 'gift_not_found'; end if;
 update public.profiles set stars=stars-v_price,updated_at=now()
 where user_id=auth.uid() and stars>=v_price returning stars into v_balance;
 if not found then raise exception 'not_enough_stars'; end if;
 insert into public.user_gifts(owner_id,gift_id,sender_id) values(v_recipient,p_gift_id,auth.uid());
 return jsonb_build_object('success',true,'balance',v_balance);
end; $$;
revoke all on function public.send_gift(text,text) from public,anon;
grant execute on function public.send_gift(text,text) to authenticated;

create or replace function public.toggle_gift_pin(p_gift_uuid uuid,p_pinned boolean)
returns jsonb language plpgsql security definer set search_path=public as $$
begin
 if auth.uid() is null then raise exception 'not_authenticated'; end if;
 update public.user_gifts set pinned=p_pinned where id=p_gift_uuid and owner_id=auth.uid();
 if not found then raise exception 'gift_not_found'; end if;
 return jsonb_build_object('success',true,'pinned',p_pinned);
end; $$;
revoke all on function public.toggle_gift_pin(uuid,boolean) from public,anon;
grant execute on function public.toggle_gift_pin(uuid,boolean) to authenticated;

create or replace function public.create_group(p_title text,p_usernames text[])
returns uuid language plpgsql security definer set search_path=public as $$
declare v_group uuid; v_name text; v_uid uuid;
begin
 if auth.uid() is null then raise exception 'not_authenticated'; end if;
 if exists(select 1 from public.profiles where user_id=auth.uid() and is_banned) then raise exception 'account_banned'; end if;
 if length(trim(coalesce(p_title,''))) not between 1 and 80 then raise exception 'invalid_group_title'; end if;
 insert into public.groups(title,owner_id) values(trim(p_title),auth.uid()) returning id into v_group;
 insert into public.group_members(group_id,user_id,role) values(v_group,auth.uid(),'owner');
 foreach v_name in array coalesce(p_usernames,'{}'::text[]) loop
  select user_id into v_uid from public.profiles where lower(username)=lower(trim(leading '@' from v_name)) and not is_banned;
  if v_uid is null then raise exception 'member_not_found:%',v_name; end if;
  if v_uid<>auth.uid() then insert into public.group_members(group_id,user_id) values(v_group,v_uid) on conflict do nothing; end if;
 end loop;
 return v_group;
end; $$;
revoke all on function public.create_group(text,text[]) from public,anon;
grant execute on function public.create_group(text,text[]) to authenticated;

update public.gift_catalog set active=false where gift_id in ('rose','teddy','heart','crystal','watch');
insert into public.gift_catalog(gift_id,title,price_stars,collectible,image_key,active) values
 ('heart_3d','Сияющее сердце',10,false,'gift_01',true),
 ('blue_gift','Подарочная коробка',25,false,'gift_02',true),
 ('roses','Букет роз',50,false,'gift_03',true),
 ('teddy_heart','Мишка с сердцем',75,false,'gift_04',true),
 ('cake','Праздничный торт',100,false,'gift_05',true),
 ('champagne','Бокалы',150,false,'gift_06',true),
 ('cool_smile','Смайлик в очках',200,false,'gift_07',true),
 ('diamond','Алмаз',250,false,'gift_08',true),
 ('yacht','Яхта',300,false,'gift_09',true),
 ('crown','Корона',500,false,'gift_10',true),
 ('nft_candle','Свеча',1143,true,'nft_01',true),
 ('nft_monster','Монстрик',1348,true,'nft_02',true),
 ('nft_potion','Зелье',8105,true,'nft_03',true),
 ('nft_jester','Шут',36537,true,'nft_04',true),
 ('nft_mask','Маска',7900,true,'nft_05',true),
 ('nft_helmet','Шлем',16161,true,'nft_06',true),
 ('nft_stylus','Перо',26482,true,'nft_07',true),
 ('nft_crystals','Кристаллы',15161,true,'nft_08',true),
 ('nft_backpack','Рюкзак',40952,true,'nft_09',true)
on conflict(gift_id) do update set title=excluded.title,price_stars=excluded.price_stars,collectible=excluded.collectible,image_key=excluded.image_key,active=true;

insert into storage.buckets(id,name,public) values('avatars','avatars',true) on conflict(id) do update set public=true;
drop policy if exists "Avatar images are public" on storage.objects;
create policy "Avatar images are public" on storage.objects for select to public using(bucket_id='avatars');
drop policy if exists "Users upload own avatar" on storage.objects;
create policy "Users upload own avatar" on storage.objects for insert to authenticated with check(bucket_id='avatars' and (storage.foldername(name))[1]=auth.uid()::text);
drop policy if exists "Users update own avatar" on storage.objects;
create policy "Users update own avatar" on storage.objects for update to authenticated using(bucket_id='avatars' and (storage.foldername(name))[1]=auth.uid()::text) with check(bucket_id='avatars' and (storage.foldername(name))[1]=auth.uid()::text);

create or replace function public.is_group_member(p_group_id uuid)
returns boolean language sql stable security definer set search_path=public as $$
 select auth.uid() is not null and exists(select 1 from public.group_members where group_id=p_group_id and user_id=auth.uid());
$$;
revoke all on function public.is_group_member(uuid) from public,anon;
grant execute on function public.is_group_member(uuid) to authenticated;
drop policy if exists "Group members can view groups" on public.groups;
create policy "Group members can view groups" on public.groups for select to authenticated using (public.is_group_member(id));
drop policy if exists "Members can view group membership" on public.group_members;
create policy "Members can view group membership" on public.group_members for select to authenticated using (public.is_group_member(group_id));
drop policy if exists "Members can read group messages" on public.group_messages;
create policy "Members can read group messages" on public.group_messages for select to authenticated using (public.is_group_member(group_id));
drop policy if exists "Members can send group messages" on public.group_messages;
create policy "Members can send group messages" on public.group_messages for insert to authenticated with check (sender_id=auth.uid() and public.is_group_member(group_id));

update public.gift_catalog set active=false where gift_id in ('heart_3d','blue_gift','roses','teddy_heart','cake','champagne','cool_smile','diamond','yacht','crown');
insert into public.gift_catalog(gift_id,title,price_stars,collectible,image_key,active) values
 ('market_01','Розовые туфли',2109,false,'market_01',true),
 ('market_02','Серебряная птица',2167,false,'market_02',true),
 ('market_03','Золотое кольцо',2621,false,'market_03',true),
 ('market_04','Пустышка',1852,false,'market_04',true),
 ('market_05','Сигара',3389,false,'market_05',true),
 ('market_06','Часы',3569,false,'market_06',true),
 ('market_07','Розовый шлем',2937,false,'market_07',true),
 ('market_08','Автомобиль',6326,false,'market_08',true),
 ('market_09','Мишка',3886,false,'market_09',true),
 ('market_10','Кристаллы',5016,false,'market_10',true),
 ('market_11','Лапка',2345,false,'market_11',true),
 ('market_12','Губы',3705,false,'market_12',true),
 ('market_13','Лягушка',3525,false,'market_13',true),
 ('market_14','Лошадь',8359,false,'market_14',true),
 ('market_15','Сапфировое кольцо',4428,false,'market_15',true)
on conflict(gift_id) do update set title=excluded.title,price_stars=excluded.price_stars,collectible=false,image_key=excluded.image_key,active=true;
