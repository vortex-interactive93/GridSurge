-- ============================================================================
-- GRID SURGE // FRIENDS & CASUAL 1V1 DUELS MIGRATION
-- Run once in the Supabase SQL Editor for project: gbufjjheghppluzuwaxv
-- ============================================================================

-- 1. Ensure clash_profiles is readable by signed-in players for friend lookup & squad telemetry
ALTER TABLE IF EXISTS public.clash_profiles ENABLE ROW LEVEL SECURITY;

ALTER TABLE IF EXISTS public.clash_profiles
    ADD COLUMN IF NOT EXISTS last_seen_ms BIGINT NOT NULL DEFAULT 0;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'clash_profiles' AND policyname = 'clash_profiles_public_read'
    ) THEN
        CREATE POLICY clash_profiles_public_read
            ON public.clash_profiles
            FOR SELECT
            TO authenticated, anon
            USING (true);
    END IF;
END $$;

-- 2. Friendships table (pending requests & accepted friends)
CREATE TABLE IF NOT EXISTS public.friendships (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    requester_id TEXT NOT NULL,
    addressee_id TEXT NOT NULL,
    status TEXT NOT NULL CHECK (status IN ('pending', 'accepted')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT friendships_no_self CHECK (requester_id <> addressee_id)
);

-- Enforce at most one relationship row per unordered pair of players
CREATE UNIQUE INDEX IF NOT EXISTS idx_friendships_unordered_pair
    ON public.friendships (LEAST(requester_id, addressee_id), GREATEST(requester_id, addressee_id));

CREATE INDEX IF NOT EXISTS idx_friendships_requester ON public.friendships (requester_id, status);
CREATE INDEX IF NOT EXISTS idx_friendships_addressee ON public.friendships (addressee_id, status);

ALTER TABLE public.friendships ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS friendships_select_own ON public.friendships;
CREATE POLICY friendships_select_own
    ON public.friendships FOR SELECT
    TO authenticated
    USING (auth.uid()::text = requester_id OR auth.uid()::text = addressee_id);

DROP POLICY IF EXISTS friendships_insert_requester ON public.friendships;
CREATE POLICY friendships_insert_requester
    ON public.friendships FOR INSERT
    TO authenticated
    WITH CHECK (auth.uid()::text = requester_id AND status = 'pending');

DROP POLICY IF EXISTS friendships_update_addressee ON public.friendships;
CREATE POLICY friendships_update_addressee
    ON public.friendships FOR UPDATE
    TO authenticated
    USING (auth.uid()::text = addressee_id)
    WITH CHECK (auth.uid()::text = addressee_id);

DROP POLICY IF EXISTS friendships_delete_participant ON public.friendships;
CREATE POLICY friendships_delete_participant
    ON public.friendships FOR DELETE
    TO authenticated
    USING (auth.uid()::text = requester_id OR auth.uid()::text = addressee_id);

-- 3. Casual 1v1 Friend Duel Invites (Unranked private rooms; never touches MMR or Ranked Clash leaderboards)
CREATE TABLE IF NOT EXISTS public.clash_friend_invites (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    room_id TEXT NOT NULL,
    sender_id TEXT NOT NULL,
    sender_callsign TEXT NOT NULL,
    sender_mmr INT NOT NULL DEFAULT 500,
    sender_avatar_key TEXT NOT NULL DEFAULT 'avatar_caucasian_male',
    receiver_id TEXT NOT NULL,
    shared_seed BIGINT NOT NULL DEFAULT 1337,
    status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'accepted', 'declined', 'cancelled', 'completed', 'expired')),
    start_epoch_ms BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_friend_invites_receiver ON public.clash_friend_invites (receiver_id, status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_friend_invites_sender ON public.clash_friend_invites (sender_id, status, created_at DESC);

ALTER TABLE public.clash_friend_invites ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS friend_invites_select_own ON public.clash_friend_invites;
CREATE POLICY friend_invites_select_own
    ON public.clash_friend_invites FOR SELECT
    TO authenticated
    USING (auth.uid()::text = sender_id OR auth.uid()::text = receiver_id);

DROP POLICY IF EXISTS friend_invites_insert_sender ON public.clash_friend_invites;
CREATE POLICY friend_invites_insert_sender
    ON public.clash_friend_invites FOR INSERT
    TO authenticated
    WITH CHECK (auth.uid()::text = sender_id);

DROP POLICY IF EXISTS friend_invites_update_participant ON public.clash_friend_invites;
CREATE POLICY friend_invites_update_participant
    ON public.clash_friend_invites FOR UPDATE
    TO authenticated
    USING (auth.uid()::text = sender_id OR auth.uid()::text = receiver_id)
    WITH CHECK (auth.uid()::text = sender_id OR auth.uid()::text = receiver_id);

-- 4. Server-anchored RPCs for synchronized seed & start epoch across both devices
CREATE OR REPLACE FUNCTION public.create_friend_clash_invite(
    p_sender_id TEXT,
    p_sender_callsign TEXT,
    p_sender_mmr INT,
    p_sender_avatar_key TEXT,
    p_receiver_id TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_invite_id UUID;
    v_room_id TEXT;
    v_seed BIGINT;
BEGIN
    IF auth.uid()::text <> p_sender_id THEN
        RAISE EXCEPTION 'Unauthorized sender';
    END IF;

    -- Cancel any stale pending invites from this sender
    UPDATE public.clash_friend_invites
    SET status = 'cancelled'
    WHERE sender_id = p_sender_id AND status = 'pending';

    v_room_id := 'FRIEND_DUEL_' || replace(gen_random_uuid()::text, '-', '');
    v_seed := (floor(random() * 899999999)::bigint + 100000000);

    INSERT INTO public.clash_friend_invites (
        room_id, sender_id, sender_callsign, sender_mmr, sender_avatar_key, receiver_id, shared_seed, status
    ) VALUES (
        v_room_id, p_sender_id, p_sender_callsign, p_sender_mmr, p_sender_avatar_key, p_receiver_id, v_seed, 'pending'
    )
    RETURNING id INTO v_invite_id;

    RETURN jsonb_build_object(
        'invite_id', v_invite_id::text,
        'room_id', v_room_id,
        'shared_seed', v_seed,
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
        'start_epoch_ms', v_row.start_epoch_ms,
        'server_now_ms', v_server_now_ms
    );
END;
$$;
