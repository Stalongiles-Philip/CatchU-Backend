-- Demo people and meetings for local development and tests. Never loaded in production.
-- Both backends run this file on every start. Rows that already exist are kept, except
-- that meeting times move forward so "upcoming" always has something in it.

insert into cities (id, name, state, country_code) values
  (1,  'Bengaluru',          'Karnataka',      'IN'),
  (2,  'Chennai',            'Tamil Nadu',     'IN'),
  (3,  'Coimbatore',         'Tamil Nadu',     'IN'),
  (4,  'Delhi',              'Delhi',          'IN'),
  (5,  'Hyderabad',          'Telangana',      'IN'),
  (6,  'Jaipur',             'Rajasthan',      'IN'),
  (7,  'Kochi',              'Kerala',         'IN'),
  (8,  'Kolkata',            'West Bengal',    'IN'),
  (9,  'Mumbai',             'Maharashtra',    'IN'),
  (10, 'Pune',               'Maharashtra',    'IN')
on conflict do nothing;

insert into users (id, display_name, city_id, onboarding_complete) values
  ('00000000-0000-4000-8000-000000000001', 'Asha',    1, true),
  ('00000000-0000-4000-8000-000000000002', 'Ravi',    1, true),
  ('00000000-0000-4000-8000-000000000003', 'Meera',   1, true),
  ('00000000-0000-4000-8000-000000000004', 'Karthik', 2, true),
  ('00000000-0000-4000-8000-000000000005', 'Fatima',  5, true),
  ('00000000-0000-4000-8000-000000000006', null,      null, false)
on conflict do nothing;

-- Asha knows Ravi, Meera and Karthik. Meera also knows Fatima. Stored in both directions.
insert into connections (user_id, friend_id) values
  ('00000000-0000-4000-8000-000000000001', '00000000-0000-4000-8000-000000000002'),
  ('00000000-0000-4000-8000-000000000002', '00000000-0000-4000-8000-000000000001'),
  ('00000000-0000-4000-8000-000000000001', '00000000-0000-4000-8000-000000000003'),
  ('00000000-0000-4000-8000-000000000003', '00000000-0000-4000-8000-000000000001'),
  ('00000000-0000-4000-8000-000000000001', '00000000-0000-4000-8000-000000000004'),
  ('00000000-0000-4000-8000-000000000004', '00000000-0000-4000-8000-000000000001'),
  ('00000000-0000-4000-8000-000000000003', '00000000-0000-4000-8000-000000000005'),
  ('00000000-0000-4000-8000-000000000005', '00000000-0000-4000-8000-000000000003')
on conflict do nothing;

-- Times are written as India local time, counted from today.
insert into meetings (id, organizer_id, title, place_name, starts_at, status) values
  ('00000000-0000-4000-9000-000000000001', '00000000-0000-4000-8000-000000000001',
   'Filter coffee catch-up', 'Indiranagar',
   (date_trunc('day', now() at time zone 'Asia/Kolkata') + interval '2 days 18 hours 30 minutes') at time zone 'Asia/Kolkata',
   'CONFIRMED'),
  ('00000000-0000-4000-9000-000000000002', '00000000-0000-4000-8000-000000000002',
   'Weekend badminton', 'Koramangala',
   (date_trunc('day', now() at time zone 'Asia/Kolkata') + interval '5 days 7 hours') at time zone 'Asia/Kolkata',
   'PROPOSED'),
  ('00000000-0000-4000-9000-000000000003', '00000000-0000-4000-8000-000000000004',
   'Beach walk', 'Besant Nagar, Chennai',
   (date_trunc('day', now() at time zone 'Asia/Kolkata') - interval '7 days' + interval '17 hours') at time zone 'Asia/Kolkata',
   'COMPLETED'),
  ('00000000-0000-4000-9000-000000000004', '00000000-0000-4000-8000-000000000003',
   'Book club', 'Online',
   (date_trunc('day', now() at time zone 'Asia/Kolkata') + interval '3 days 20 hours') at time zone 'Asia/Kolkata',
   'CONFIRMED')
on conflict (id) do update set starts_at = excluded.starts_at;

insert into meeting_participants (meeting_id, user_id, rsvp) values
  ('00000000-0000-4000-9000-000000000001', '00000000-0000-4000-8000-000000000001', 'ACCEPTED'),
  ('00000000-0000-4000-9000-000000000001', '00000000-0000-4000-8000-000000000002', 'ACCEPTED'),
  ('00000000-0000-4000-9000-000000000001', '00000000-0000-4000-8000-000000000003', 'PENDING'),
  ('00000000-0000-4000-9000-000000000002', '00000000-0000-4000-8000-000000000002', 'ACCEPTED'),
  ('00000000-0000-4000-9000-000000000002', '00000000-0000-4000-8000-000000000001', 'PENDING'),
  ('00000000-0000-4000-9000-000000000003', '00000000-0000-4000-8000-000000000004', 'ACCEPTED'),
  ('00000000-0000-4000-9000-000000000003', '00000000-0000-4000-8000-000000000001', 'ACCEPTED'),
  ('00000000-0000-4000-9000-000000000004', '00000000-0000-4000-8000-000000000003', 'ACCEPTED'),
  ('00000000-0000-4000-9000-000000000004', '00000000-0000-4000-8000-000000000005', 'MAYBE')
on conflict do nothing;
