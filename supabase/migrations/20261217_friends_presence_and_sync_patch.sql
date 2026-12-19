-- ============================================================================
-- GRID SURGE // INCREMENTAL UPDATE: ONLINE PRESENCE + 6S DUEL SYNC WINDOW
-- Run once in the Supabase SQL Editor (only needed if you already ran the first script)
-- ============================================================================

ALTER TABLE IF EXISTS public.clash_profiles
    ADD COLUMN IF NOT EXISTS last_seen_ms BIGINT NOT NULL DEFAULT 0;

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
