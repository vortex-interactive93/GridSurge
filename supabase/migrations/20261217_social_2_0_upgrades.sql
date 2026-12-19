-- ============================================================================
-- GRID SURGE // SOCIAL 2.0 UPGRADES MIGRATION
-- Safe to run on top of existing Friends migration (fully idempotent)
-- ============================================================================

-- 1. Rich Presence + Equipped Skin on clash_profiles
ALTER TABLE IF EXISTS public.clash_profiles
    ADD COLUMN IF NOT EXISTS last_seen_ms BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS activity_status TEXT NOT NULL DEFAULT 'IN_HUB',
    ADD COLUMN IF NOT EXISTS equipped_skin_id TEXT NOT NULL DEFAULT 'glass';

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'clash_profiles' AND policyname = 'clash_profiles_update_own'
    ) THEN
        CREATE POLICY clash_profiles_update_own
            ON public.clash_profiles
            FOR UPDATE
            TO authenticated
            USING (auth.uid()::text = user_id)
            WITH CHECK (auth.uid()::text = user_id);
    END IF;
END $$;

-- 2. Custom Casual Duel Rulesets on clash_friend_invites + RPCs
ALTER TABLE IF EXISTS public.clash_friend_invites
    ADD COLUMN IF NOT EXISTS ruleset TEXT NOT NULL DEFAULT 'standard';

DROP FUNCTION IF EXISTS public.create_friend_clash_invite(TEXT, TEXT, INT, TEXT, TEXT);

CREATE OR REPLACE FUNCTION public.create_friend_clash_invite(
    p_sender_id TEXT,
    p_sender_callsign TEXT,
    p_sender_mmr INT,
    p_sender_avatar_key TEXT,
    p_receiver_id TEXT,
    p_ruleset TEXT DEFAULT 'standard'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_invite_id UUID;
    v_room_id TEXT;
    v_seed BIGINT;
    v_clean_ruleset TEXT;
BEGIN
    IF auth.uid()::text <> p_sender_id THEN
        RAISE EXCEPTION 'Unauthorized sender';
    END IF;

    v_clean_ruleset := CASE
        WHEN p_ruleset IN ('standard', 'pure_skill', 'hyper_60s') THEN p_ruleset
        ELSE 'standard'
    END;

    UPDATE public.clash_friend_invites
    SET status = 'cancelled'
    WHERE sender_id = p_sender_id AND status = 'pending';

    v_room_id := 'FRIEND_DUEL_' || replace(gen_random_uuid()::text, '-', '');
    v_seed := (floor(random() * 899999999)::bigint + 100000000);

    INSERT INTO public.clash_friend_invites (
        room_id, sender_id, sender_callsign, sender_mmr, sender_avatar_key,
        receiver_id, shared_seed, ruleset, status
    ) VALUES (
        v_room_id, p_sender_id, p_sender_callsign, p_sender_mmr, p_sender_avatar_key,
        p_receiver_id, v_seed, v_clean_ruleset, 'pending'
    )
    RETURNING id INTO v_invite_id;

    RETURN jsonb_build_object(
        'invite_id', v_invite_id::text,
        'room_id', v_room_id,
        'shared_seed', v_seed,
        'ruleset', v_clean_ruleset,
        'status', 'pending'
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.accept_friend_clash_invite(
    p_invite_id UUID,
    p_receiver_id TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_row public.clash_friend_invites%ROWTYPE;
    v_server_now_ms BIGINT;
    v_start_epoch_ms BIGINT;
BEGIN
    IF auth.uid()::text <> p_receiver_id THEN
        RAISE EXCEPTION 'Unauthorized receiver';
    END IF;

    SELECT * INTO v_row
    FROM public.clash_friend_invites
    WHERE id = p_invite_id AND receiver_id = p_receiver_id
    FOR UPDATE;

    IF NOT FOUND OR v_row.status <> 'pending' THEN
        RETURN jsonb_build_object('status', COALESCE(v_row.status, 'not_found'));
    END IF;

    v_server_now_ms := (extract(epoch FROM clock_timestamp()) * 1000)::bigint;
    v_start_epoch_ms := v_server_now_ms + 6000;

    UPDATE public.clash_friend_invites
    SET status = 'accepted',
        start_epoch_ms = v_start_epoch_ms
    WHERE id = p_invite_id;

    RETURN jsonb_build_object(
        'status', 'accepted',
        'invite_id', v_row.id::text,
        'room_id', v_row.room_id,
        'sender_id', v_row.sender_id,
        'sender_callsign', v_row.sender_callsign,
        'sender_mmr', v_row.sender_mmr,
        'sender_avatar_key', v_row.sender_avatar_key,
        'shared_seed', v_row.shared_seed,
        'ruleset', COALESCE(v_row.ruleset, 'standard'),
        'start_epoch_ms', v_start_epoch_ms,
        'server_now_ms', v_server_now_ms
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.get_friend_clash_invite_status(
    p_invite_id UUID,
    p_user_id TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_row public.clash_friend_invites%ROWTYPE;
    v_server_now_ms BIGINT;
BEGIN
    IF auth.uid()::text <> p_user_id THEN
        RAISE EXCEPTION 'Unauthorized';
    END IF;

    SELECT * INTO v_row
    FROM public.clash_friend_invites
    WHERE id = p_invite_id AND (sender_id = p_user_id OR receiver_id = p_user_id);

    IF NOT FOUND THEN
        RETURN jsonb_build_object('status', 'not_found');
    END IF;

    v_server_now_ms := (extract(epoch FROM clock_timestamp()) * 1000)::bigint;
    RETURN jsonb_build_object(
        'status', v_row.status,
        'invite_id', v_row.id::text,
        'room_id', v_row.room_id,
        'sender_id', v_row.sender_id,
        'receiver_id', v_row.receiver_id,
        'shared_seed', v_row.shared_seed,
        'ruleset', COALESCE(v_row.ruleset, 'standard'),
        'start_epoch_ms', v_row.start_epoch_ms,
        'server_now_ms', v_server_now_ms
    );
END;
$$;

-- 3. Head-to-Head Rival Ledger (Casual Friend Duels Only)
CREATE TABLE IF NOT EXISTS public.friend_duel_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    room_id TEXT NOT NULL UNIQUE,
    player_a_id TEXT NOT NULL,
    player_b_id TEXT NOT NULL,
    winner_id TEXT NOT NULL,
    player_a_score BIGINT NOT NULL DEFAULT 0,
    player_b_score BIGINT NOT NULL DEFAULT 0,
    ruleset TEXT NOT NULL DEFAULT 'standard',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_friend_duel_history_a ON public.friend_duel_history (player_a_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_friend_duel_history_b ON public.friend_duel_history (player_b_id, created_at DESC);

ALTER TABLE public.friend_duel_history ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS friend_duel_history_select_own ON public.friend_duel_history;
CREATE POLICY friend_duel_history_select_own
    ON public.friend_duel_history FOR SELECT
    TO authenticated
    USING (auth.uid()::text = player_a_id OR auth.uid()::text = player_b_id);

CREATE OR REPLACE FUNCTION public.record_friend_duel_result(
    p_room_id TEXT,
    p_player_a_id TEXT,
    p_player_b_id TEXT,
    p_winner_id TEXT,
    p_player_a_score BIGINT,
    p_player_b_score BIGINT,
    p_ruleset TEXT DEFAULT 'standard'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
BEGIN
    IF auth.uid()::text <> p_player_a_id AND auth.uid()::text <> p_player_b_id THEN
        RAISE EXCEPTION 'Unauthorized participant';
    END IF;

    INSERT INTO public.friend_duel_history (
        room_id, player_a_id, player_b_id, winner_id,
        player_a_score, player_b_score, ruleset
    ) VALUES (
        p_room_id, p_player_a_id, p_player_b_id, p_winner_id,
        GREATEST(0, p_player_a_score), GREATEST(0, p_player_b_score), COALESCE(p_ruleset, 'standard')
    )
    ON CONFLICT (room_id) DO NOTHING;

    RETURN jsonb_build_object('status', 'recorded');
END;
$$;

-- 4. Daily Quantum Spark (Free +10 Star Gift Once Per Friend Per Day, Max 5 Claims/Day)
CREATE TABLE IF NOT EXISTS public.friend_daily_sparks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sender_id TEXT NOT NULL,
    receiver_id TEXT NOT NULL,
    day_key TEXT NOT NULL,
    claimed BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT friend_sparks_unique_day UNIQUE (sender_id, receiver_id, day_key),
    CONSTRAINT friend_sparks_no_self CHECK (sender_id <> receiver_id)
);

CREATE INDEX IF NOT EXISTS idx_friend_sparks_receiver ON public.friend_daily_sparks (receiver_id, day_key, claimed);
CREATE INDEX IF NOT EXISTS idx_friend_sparks_sender ON public.friend_daily_sparks (sender_id, day_key);

ALTER TABLE public.friend_daily_sparks ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS friend_sparks_select_own ON public.friend_daily_sparks;
CREATE POLICY friend_sparks_select_own
    ON public.friend_daily_sparks FOR SELECT
    TO authenticated
    USING (auth.uid()::text = sender_id OR auth.uid()::text = receiver_id);

DROP POLICY IF EXISTS friend_sparks_insert_sender ON public.friend_daily_sparks;
CREATE POLICY friend_sparks_insert_sender
    ON public.friend_daily_sparks FOR INSERT
    TO authenticated
    WITH CHECK (auth.uid()::text = sender_id AND sender_id <> receiver_id);

DROP POLICY IF EXISTS friend_sparks_update_receiver ON public.friend_daily_sparks;
CREATE POLICY friend_sparks_update_receiver
    ON public.friend_daily_sparks FOR UPDATE
    TO authenticated
    USING (auth.uid()::text = receiver_id)
    WITH CHECK (auth.uid()::text = receiver_id);

CREATE OR REPLACE FUNCTION public.send_daily_friend_spark(
    p_sender_id TEXT,
    p_receiver_id TEXT,
    p_day_key TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_inserted_id UUID;
BEGIN
    IF auth.uid()::text <> p_sender_id OR p_sender_id = p_receiver_id THEN
        RAISE EXCEPTION 'Unauthorized spark sender';
    END IF;

    INSERT INTO public.friend_daily_sparks (sender_id, receiver_id, day_key)
    VALUES (p_sender_id, p_receiver_id, p_day_key)
    ON CONFLICT (sender_id, receiver_id, day_key) DO NOTHING
    RETURNING id INTO v_inserted_id;

    IF v_inserted_id IS NULL THEN
        RETURN jsonb_build_object('status', 'already_sent');
    END IF;
    RETURN jsonb_build_object('status', 'sent', 'spark_id', v_inserted_id::text);
END;
$$;

CREATE OR REPLACE FUNCTION public.claim_daily_friend_spark(
    p_spark_id UUID,
    p_receiver_id TEXT,
    p_day_key TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_row public.friend_daily_sparks%ROWTYPE;
    v_claimed_today INT;
BEGIN
    IF auth.uid()::text <> p_receiver_id THEN
        RAISE EXCEPTION 'Unauthorized spark claimer';
    END IF;

    SELECT * INTO v_row
    FROM public.friend_daily_sparks
    WHERE id = p_spark_id AND receiver_id = p_receiver_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RETURN jsonb_build_object('status', 'not_found', 'stars', 0);
    END IF;

    IF v_row.claimed THEN
        RETURN jsonb_build_object('status', 'already_claimed', 'stars', 0);
    END IF;

    SELECT COUNT(*) INTO v_claimed_today
    FROM public.friend_daily_sparks
    WHERE receiver_id = p_receiver_id AND day_key = p_day_key AND claimed = true;

    IF v_claimed_today >= 5 THEN
        RETURN jsonb_build_object('status', 'daily_cap_reached', 'stars', 0);
    END IF;

    UPDATE public.friend_daily_sparks
    SET claimed = true
    WHERE id = p_spark_id;

    RETURN jsonb_build_object('status', 'claimed', 'stars', 10);
END;
$$;

-- 5. Preset Tactical Pings (Zero Free-Text Moderation Risk)
CREATE TABLE IF NOT EXISTS public.friend_pings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sender_id TEXT NOT NULL,
    sender_callsign TEXT NOT NULL,
    receiver_id TEXT NOT NULL,
    ping_code TEXT NOT NULL CHECK (ping_code IN ('up_for_duel', 'beat_my_glitch', 'gg', 'one_more')),
    seen BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_friend_pings_receiver ON public.friend_pings (receiver_id, seen, created_at DESC);

ALTER TABLE public.friend_pings ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS friend_pings_select_own ON public.friend_pings;
CREATE POLICY friend_pings_select_own
    ON public.friend_pings FOR SELECT
    TO authenticated
    USING (auth.uid()::text = sender_id OR auth.uid()::text = receiver_id);

DROP POLICY IF EXISTS friend_pings_insert_sender ON public.friend_pings;
CREATE POLICY friend_pings_insert_sender
    ON public.friend_pings FOR INSERT
    TO authenticated
    WITH CHECK (auth.uid()::text = sender_id AND sender_id <> receiver_id);

DROP POLICY IF EXISTS friend_pings_update_receiver ON public.friend_pings;
CREATE POLICY friend_pings_update_receiver
    ON public.friend_pings FOR UPDATE
    TO authenticated
    USING (auth.uid()::text = receiver_id)
    WITH CHECK (auth.uid()::text = receiver_id);

-- Force Supabase PostgREST to reload schema cache immediately
NOTIFY pgrst, 'reload schema';
