-- Plan decision 3: finishing onboarding no longer needs a city. The app takes the city from the
-- location later, and users without location pick one themselves. A name is still needed: friends
-- see it.
alter table users
    drop constraint users_onboarded_have_name_and_city,
    add constraint users_onboarded_have_name
        check (not onboarding_complete or display_name is not null);
